import type {Metadata} from 'next';
import './guardians.css';

/** Public intro page for parents: what guardian mode shows, how to connect, and the APK download. */
const APK='/download/StudyGrid.apk';
const VERSION='3.5';

export const metadata: Metadata = {
 title:'StudyGrid 보호자 안내 · 아이의 공부를 함께 응원해요',
 description:'자녀의 StudyGrid 공부 기록을 보호자 휴대폰에서 확인하세요. 실시간 상태, 오늘 요약, 자녀가 수락할 때만 열리는 LIVE.',
};

const features=[
 {t:'지금 공부 중인지',d:'집중 중인지, 어떤 과목을 하고 있는지 실시간으로 보여 줘요.',i:'●'},
 {t:'오늘 요약',d:'오늘 공부한 시간과 과목별 목표 달성 정도를 한눈에.',i:'◔'},
 {t:'하루 타임라인',d:'시간대별 공부 흐름과 기록을 자세히 볼 수 있어요.',i:'▦'},
 {t:'LIVE',d:'요청하면 자녀가 수락했을 때만 화면 너머 공부 모습을 잠깐 볼 수 있어요.',i:'◉'},
];

const steps=[
 {t:'앱 설치 후 Google 로그인',d:'아래 버튼으로 보호자 휴대폰에 StudyGrid를 설치하고 Google 계정으로 로그인해요. iPhone은 웹앱으로 이용해요.'},
 {t:'설정 › 보호자 › 자녀 추가',d:'QR 코드와 6자리 코드가 나와요. 10분 동안 한 번만 쓸 수 있어요.'},
 {t:'자녀가 수락',d:'자녀가 자기 앱의 설정 › 보호자 연결에서 QR을 스캔하거나 코드를 입력하고, 공유 항목을 확인한 뒤 수락하면 끝.'},
];

const promises=[
 'LIVE는 자녀가 수락해야만 열려요. 거절하거나 “잠시만요”를 누를 수도 있어요.',
 '영상만 보여요. 마이크는 아예 사용하지 않아요.',
 '녹화하거나 저장하지 않아요.',
 'LIVE 요청은 자녀마다 10분에 한 번만 보낼 수 있어요.',
 '연결은 자녀와 보호자 누구든 언제든지 해제할 수 있어요.',
];

const faq=[
 {q:'설치할 때 경고가 나와요.',a:'Play 스토어 밖에서 받은 앱이라 Android가 확인 창을 띄워요. “이 출처 허용”을 켜고, Play 프로텍트 창이 뜨면 “세부정보 › 무시하고 설치”를 눌러 주세요.'},
 {q:'iPhone도 되나요?',a:'네. Safari에서 stdgrid.vercel.app을 열고 공유 › 홈 화면에 추가를 누르면 앱처럼 쓸 수 있어요.'},
 {q:'자녀 앱과 같은 앱인가요?',a:'네, 같은 앱이에요. 자녀를 등록한 계정은 자동으로 보호자 모드가 되어 자녀 현황과 설정만 보여요. 자녀를 모두 해제하면 일반 모드로 돌아가요.'},
 {q:'여러 자녀를 연결할 수 있나요?',a:'네. 자녀 추가를 반복하면 자녀 목록에서 각각 볼 수 있어요.'},
];

export default function Guardians(){
 return <main className="gd">
  <header className="gd-top">
   <a className="gd-brand" href="/"><img src="/icon-192.png" alt="" width={28} height={28}/>StudyGrid</a>
   <span className="gd-chip">보호자용</span>
  </header>

  <section className="gd-hero">
   <p className="gd-eyebrow">보호자 안내</p>
   <h1>지켜보는 게 아니라,<br/><em>함께 응원하는</em> 공부.</h1>
   <p className="gd-lede">자녀의 StudyGrid 공부 기록을 보호자 휴대폰에서 확인하세요. 자녀가 직접 연결을 수락해야 시작돼요.</p>
   <div className="gd-cta">
    <a className="gd-btn gd-primary" href={APK} download="StudyGrid.apk">
     <span className="gd-btn-main">Android 앱 다운로드</span>
     <span className="gd-btn-sub">APK · 버전 {VERSION}</span>
    </a>
    <a className="gd-btn" href="/">
     <span className="gd-btn-main">iPhone · PC는 웹앱으로</span>
     <span className="gd-btn-sub">stdgrid.vercel.app</span>
    </a>
   </div>
  </section>

  <section className="gd-sec">
   <h2>보호자 화면에서 볼 수 있는 것</h2>
   <div className="gd-grid">
    {features.map(f=><article key={f.t} className="gd-card"><span className="gd-ico" aria-hidden>{f.i}</span><h3>{f.t}</h3><p>{f.d}</p></article>)}
   </div>
  </section>

  <section className="gd-sec">
   <h2>연결은 3단계</h2>
   <ol className="gd-steps">
    {steps.map((s,n)=><li key={s.t} className="gd-card"><span className="gd-num">{n+1}</span><div><h3>{s.t}</h3><p>{s.d}</p></div></li>)}
   </ol>
  </section>

  <section className="gd-sec">
   <h2>자녀와의 약속</h2>
   <ul className="gd-card gd-promise">
    {promises.map(p=><li key={p}><span aria-hidden>✓</span>{p}</li>)}
   </ul>
  </section>

  <section className="gd-sec">
   <h2>자주 묻는 질문</h2>
   <div className="gd-faq">
    {faq.map(f=><details key={f.q} className="gd-card"><summary>{f.q}</summary><p>{f.a}</p></details>)}
   </div>
  </section>

  <section className="gd-sec gd-end">
   <a className="gd-btn gd-primary" href={APK} download="StudyGrid.apk">
    <span className="gd-btn-main">Android 앱 다운로드</span>
    <span className="gd-btn-sub">APK · 버전 {VERSION}</span>
   </a>
  </section>

  <footer className="gd-foot">Made by HS</footer>
 </main>;
}
