//! StudyGrid 미디어 도우미.
//!
//! 브라우저는 다른 앱이 재생 중인 곡을 읽을 수 없어서, 이 작은 프로그램이 Windows 미디어 제어
//! (볼륨 키를 누르면 뜨는 그 창)에서 지금 곡을 읽어 127.0.0.1에서만 StudyGrid 웹에 알려 준다.
//!
//! 가볍게 만든 방식
//! - 창·트레이 없이 백그라운드로만 돈다.
//! - 계속 확인(폴링)하지 않는다. Windows가 곡·재생 상태가 바뀌었다고 알려 줄 때만 깨어난다.
//! - 웹이 열려 있지 않으면 사실상 아무 일도 하지 않는다. 연결 확인은 30초에 한 번뿐이다.
//! - 앨범 표지는 곡이 바뀔 때만 한 번 읽는다.
//!
//! 보안: 127.0.0.1에만 열고, StudyGrid 주소(Origin)와 Host가 맞는 요청에만 답한다.
//! 끄기·자동 실행 해제: `StudyGridMedia.exe --remove`
#![windows_subsystem = "windows"]

use std::io::{BufRead, BufReader, Read, Write};
use std::net::{Shutdown, TcpListener, TcpStream};
use std::os::windows::process::CommandExt;
use std::process::Command;
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use windows::core::Interface;
use windows::Foundation::TypedEventHandler;
use windows::Media::Control::{
    GlobalSystemMediaTransportControlsSession as Session,
    GlobalSystemMediaTransportControlsSessionManager as Manager,
    GlobalSystemMediaTransportControlsSessionPlaybackStatus as Status,
};
use windows::Storage::Streams::{DataReader, IInputStream};
use windows::Win32::System::WinRT::{RoInitialize, RO_INIT_MULTITHREADED};

const PORT: u16 = 41721;
const ORIGINS: [&str; 3] = ["https://stdgrid.vercel.app", "http://localhost:3000", "http://127.0.0.1:3000"];
const RUN_KEY: &str = r"HKCU\Software\Microsoft\Windows\CurrentVersion\Run";
const NO_WINDOW: u32 = 0x0800_0000;
/// Windows FILETIME(1601년 기준 100ns)과 유닉스 시간(1970년 기준 ms)의 차이.
const EPOCH_DIFF: i64 = 116_444_736_000_000_000;

enum Msg {
    Rewatch,
    Refresh,
}

#[derive(Default)]
struct Art {
    key: String,
    version: u32,
    kind: String,
    bytes: Vec<u8>,
}

struct Hub {
    state: Mutex<String>,
    session: Mutex<Option<Session>>,
    clients: Mutex<Vec<TcpStream>>,
    art: Mutex<Art>,
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    if args.iter().any(|a| a == "--remove") {
        reg(&["delete", RUN_KEY, "/v", "StudyGridMedia", "/f"]);
        quit_running();
        return;
    }
    // 이미 떠 있으면 포트를 못 잡으므로 조용히 끝낸다 (중복 실행 방지).
    let Ok(listener) = TcpListener::bind(("127.0.0.1", PORT)) else { return };
    if let Ok(exe) = std::env::current_exe() {
        let path = format!("\"{}\"", exe.display());
        reg(&["add", RUN_KEY, "/v", "StudyGridMedia", "/t", "REG_SZ", "/d", &path, "/f"]);
    }
    unsafe {
        let _ = RoInitialize(RO_INIT_MULTITHREADED);
    }

    let hub = Arc::new(Hub {
        state: Mutex::new("{\"session\":false}".into()),
        session: Mutex::new(None),
        clients: Mutex::new(Vec::new()),
        art: Mutex::new(Art::default()),
    });
    let (tx, rx) = channel();
    {
        let (hub, tx) = (hub.clone(), tx.clone());
        thread::spawn(move || watch(hub, tx, rx));
    }
    {
        // 30초마다 빈 줄을 보내 닫힌 연결을 정리한다. 다른 일은 하지 않는다.
        let hub = hub.clone();
        thread::spawn(move || loop {
            thread::sleep(Duration::from_secs(30));
            hub.clients.lock().unwrap().retain_mut(|c| c.write_all(b":\n\n").and_then(|_| c.flush()).is_ok());
        });
    }
    for stream in listener.incoming().flatten() {
        let (hub, tx) = (hub.clone(), tx.clone());
        thread::spawn(move || {
            if handle(stream, &hub, &tx) == Some(true) {
                std::process::exit(0);
            }
        });
    }
}

fn reg(args: &[&str]) {
    let _ = Command::new("reg").args(args).creation_flags(NO_WINDOW).status();
}

fn quit_running() {
    if let Ok(mut s) = TcpStream::connect(("127.0.0.1", PORT)) {
        let _ = s.write_all(format!("POST /quit HTTP/1.1\r\nHost: 127.0.0.1:{PORT}\r\nContent-Length: 0\r\n\r\n").as_bytes());
        let _ = s.read(&mut [0u8; 64]);
    }
}

/// Windows가 알려 줄 때만 깨어나서 지금 곡을 다시 읽는다.
fn watch(hub: Arc<Hub>, tx: Sender<Msg>, rx: Receiver<Msg>) {
    let Ok(manager) = Manager::RequestAsync().and_then(|op| op.get()) else { return };
    {
        let tx = tx.clone();
        let _ = manager.CurrentSessionChanged(&TypedEventHandler::new(move |_, _| {
            let _ = tx.send(Msg::Rewatch);
            Ok(())
        }));
    }
    let mut unhook: Vec<Box<dyn FnOnce() + Send>> = Vec::new();
    let mut rewatch = true;
    loop {
        if rewatch {
            for f in unhook.drain(..) {
                f();
            }
            let session = manager.GetCurrentSession().ok();
            if let Some(s) = &session {
                unhook = hook(s, &tx);
            }
            *hub.session.lock().unwrap() = session;
        }
        let next = hub.session.lock().unwrap().as_ref().map(|s| snapshot(s, &hub)).unwrap_or_else(|| "{\"session\":false}".into());
        let changed = {
            let mut state = hub.state.lock().unwrap();
            let changed = *state != next;
            *state = next.clone();
            changed
        };
        if changed {
            let line = format!("data: {next}\n\n");
            hub.clients.lock().unwrap().retain_mut(|c| c.write_all(line.as_bytes()).and_then(|_| c.flush()).is_ok());
        }
        // 다음 알림까지 잠든다. 한꺼번에 오는 알림은 0.1초 모아서 한 번만 처리한다.
        let Ok(first) = rx.recv() else { return };
        rewatch = matches!(first, Msg::Rewatch);
        thread::sleep(Duration::from_millis(100));
        while let Ok(m) = rx.try_recv() {
            rewatch |= matches!(m, Msg::Rewatch);
        }
    }
}

fn hook(s: &Session, tx: &Sender<Msg>) -> Vec<Box<dyn FnOnce() + Send>> {
    let mut out: Vec<Box<dyn FnOnce() + Send>> = Vec::new();
    let t = tx.clone();
    if let Ok(token) = s.MediaPropertiesChanged(&TypedEventHandler::new(move |_, _| {
        let _ = t.send(Msg::Refresh);
        Ok(())
    })) {
        let s = s.clone();
        out.push(Box::new(move || {
            let _ = s.RemoveMediaPropertiesChanged(token);
        }));
    }
    let t = tx.clone();
    if let Ok(token) = s.PlaybackInfoChanged(&TypedEventHandler::new(move |_, _| {
        let _ = t.send(Msg::Refresh);
        Ok(())
    })) {
        let s = s.clone();
        out.push(Box::new(move || {
            let _ = s.RemovePlaybackInfoChanged(token);
        }));
    }
    let t = tx.clone();
    if let Ok(token) = s.TimelinePropertiesChanged(&TypedEventHandler::new(move |_, _| {
        let _ = t.send(Msg::Refresh);
        Ok(())
    })) {
        let s = s.clone();
        out.push(Box::new(move || {
            let _ = s.RemoveTimelinePropertiesChanged(token);
        }));
    }
    out
}

fn now_ms() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as i64).unwrap_or(0)
}

fn snapshot(s: &Session, hub: &Hub) -> String {
    let read = || -> windows::core::Result<String> {
        let p = s.TryGetMediaPropertiesAsync()?.get()?;
        let (title, artist, album) = (p.Title()?.to_string(), p.Artist()?.to_string(), p.AlbumTitle()?.to_string());
        let app = s.SourceAppUserModelId()?.to_string();
        let info = s.GetPlaybackInfo()?;
        let playing = info.PlaybackStatus()? == Status::Playing;
        let controls = info.Controls()?;
        let (prev, next) = (controls.IsPreviousEnabled().unwrap_or(false), controls.IsNextEnabled().unwrap_or(false));
        let (mut position, mut duration, mut observed) = (0i64, 0i64, now_ms());
        if let Ok(t) = s.GetTimelineProperties() {
            position = t.Position().map(|v| v.Duration / 10_000).unwrap_or(0);
            duration = match (t.StartTime(), t.EndTime()) {
                (Ok(a), Ok(b)) => (b.Duration - a.Duration) / 10_000,
                _ => 0,
            };
            if let Ok(u) = t.LastUpdatedTime() {
                if u.UniversalTime > EPOCH_DIFF {
                    observed = (u.UniversalTime - EPOCH_DIFF) / 10_000;
                }
            }
        }
        // 표지는 곡이 바뀔 때만 다시 읽는다.
        let key = format!("{app}\u{1}{title}\u{1}{artist}\u{1}{album}");
        let art = {
            let mut a = hub.art.lock().unwrap();
            if a.key != key {
                a.key = key;
                a.version += 1;
                match thumbnail(&p) {
                    Some((kind, bytes)) => {
                        a.kind = kind;
                        a.bytes = bytes;
                    }
                    None => a.bytes.clear(),
                }
            }
            if a.bytes.is_empty() { 0 } else { a.version }
        };
        Ok(format!(
            "{{\"session\":true,\"app\":{},\"title\":{},\"artist\":{},\"album\":{},\"playing\":{playing},\"position\":{position},\"duration\":{duration},\"observed\":{observed},\"prev\":{prev},\"next\":{next},\"art\":{art}}}",
            json(&app), json(&title), json(&artist), json(&album)
        ))
    };
    read().unwrap_or_else(|_| "{\"session\":false}".into())
}

fn thumbnail(p: &windows::Media::Control::GlobalSystemMediaTransportControlsSessionMediaProperties) -> Option<(String, Vec<u8>)> {
    let stream = p.Thumbnail().ok()?.OpenReadAsync().ok()?.get().ok()?;
    let size = stream.Size().ok()?;
    if size == 0 || size > 4_000_000 {
        return None;
    }
    let kind = stream.ContentType().map(|t| t.to_string()).unwrap_or_default();
    let reader = DataReader::CreateDataReader(&stream.cast::<IInputStream>().ok()?).ok()?;
    reader.LoadAsync(size as u32).ok()?.get().ok()?;
    let mut bytes = vec![0u8; size as usize];
    reader.ReadBytes(&mut bytes).ok()?;
    Some((if kind.starts_with("image/") { kind } else { "image/jpeg".into() }, bytes))
}

fn json(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 2);
    out.push('"');
    for c in s.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => out.push_str(&format!("\\u{:04x}", c as u32)),
            c => out.push(c),
        }
    }
    out.push('"');
    out
}

/// 요청 하나를 처리한다. `Some(true)`면 도우미를 끝낸다.
fn handle(mut stream: TcpStream, hub: &Hub, tx: &Sender<Msg>) -> Option<bool> {
    stream.set_read_timeout(Some(Duration::from_secs(5))).ok()?;
    let mut reader = BufReader::new(stream.try_clone().ok()?);
    let mut first = String::new();
    reader.read_line(&mut first).ok()?;
    let mut parts = first.split_whitespace();
    let (method, target) = (parts.next()?.to_string(), parts.next()?.to_string());
    let (mut origin, mut host) = (String::new(), String::new());
    for _ in 0..64 {
        let mut line = String::new();
        if reader.read_line(&mut line).ok()? == 0 || line.trim().is_empty() {
            break;
        }
        if let Some((k, v)) = line.split_once(':') {
            match k.trim().to_ascii_lowercase().as_str() {
                "origin" => origin = v.trim().to_string(),
                "host" => host = v.trim().to_string(),
                _ => {}
            }
        }
    }
    let path = target.split('?').next().unwrap_or("").to_string();
    // DNS 리바인딩 방지: 127.0.0.1/localhost로 직접 온 요청만 받는다.
    if host != format!("127.0.0.1:{PORT}") && host != format!("localhost:{PORT}") {
        return reply(&mut stream, "421 Misdirected Request", "", "text/plain", b"");
    }
    // 브라우저가 아닌 이 PC의 프로그램(--remove)만 Origin 없이 끌 수 있다.
    if method == "POST" && path == "/quit" && origin.is_empty() {
        reply(&mut stream, "204 No Content", "", "text/plain", b"");
        return Some(true);
    }
    if !ORIGINS.contains(&origin.as_str()) {
        return reply(&mut stream, "403 Forbidden", "", "text/plain", b"");
    }
    let cors = format!("Access-Control-Allow-Origin: {origin}\r\nVary: Origin\r\n");
    if method == "OPTIONS" {
        let extra = format!("{cors}Access-Control-Allow-Methods: GET, POST\r\nAccess-Control-Allow-Private-Network: true\r\nAccess-Control-Max-Age: 600\r\n");
        return reply(&mut stream, "204 No Content", &extra, "text/plain", b"");
    }
    match (method.as_str(), path.as_str()) {
        ("GET", "/events") => {
            let state = hub.state.lock().unwrap().clone();
            let head = format!("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-store\r\nX-Accel-Buffering: no\r\n{cors}\r\nretry: 30000\ndata: {state}\n\n");
            stream.write_all(head.as_bytes()).ok()?;
            stream.flush().ok()?;
            stream.set_read_timeout(None).ok()?;
            hub.clients.lock().unwrap().push(stream);
            None
        }
        ("GET", "/state") => {
            let state = hub.state.lock().unwrap().clone();
            reply(&mut stream, "200 OK", &cors, "application/json", state.as_bytes())
        }
        ("GET", "/art") => {
            let (kind, bytes) = {
                let a = hub.art.lock().unwrap();
                (a.kind.clone(), a.bytes.clone())
            };
            if bytes.is_empty() {
                reply(&mut stream, "404 Not Found", &cors, "text/plain", b"")
            } else {
                reply(&mut stream, "200 OK", &format!("{cors}Cache-Control: max-age=86400\r\n"), &kind, &bytes)
            }
        }
        ("POST", "/play" | "/pause" | "/toggle" | "/next" | "/previous") => {
            let session = hub.session.lock().unwrap().clone();
            let done = session.map(|s| {
                let op = match path.as_str() {
                    "/play" => s.TryPlayAsync(),
                    "/pause" => s.TryPauseAsync(),
                    "/toggle" => s.TryTogglePlayPauseAsync(),
                    "/next" => s.TrySkipNextAsync(),
                    _ => s.TrySkipPreviousAsync(),
                };
                op.and_then(|o| o.get()).unwrap_or(false)
            });
            let _ = tx.send(Msg::Refresh);
            reply(&mut stream, if done == Some(true) { "204 No Content" } else { "409 Conflict" }, &cors, "text/plain", b"")
        }
        _ => reply(&mut stream, "404 Not Found", &cors, "text/plain", b""),
    }
}

fn reply(stream: &mut TcpStream, status: &str, headers: &str, kind: &str, body: &[u8]) -> Option<bool> {
    let head = format!("HTTP/1.1 {status}\r\n{headers}Content-Type: {kind}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n", body.len());
    let _ = stream.write_all(head.as_bytes()).and_then(|_| stream.write_all(body)).and_then(|_| stream.flush());
    let _ = stream.shutdown(Shutdown::Write);
    None
}
