import type {Metadata} from 'next';
import {Download,Reveal} from './Download';
import './guardians.css';

/** /guardians: public intro page for parents, ending with the latest APK download. */
export const metadata: Metadata = {
 title:'StudyGrid 보호자 안내 · 불신에서 신뢰로',
 description:'감시가 아닌, 관심. 자녀가 허락한 만큼만 보여 주는 StudyGrid 보호자 모드와 LIVE를 소개해요.',
};

const hours=[0,0,0,0,0,0,0,0,10,35,50,20,0,0,40,55,60,30,0,15,45,60,25,0];

function Phone({children,label}:{children:React.ReactNode;label:string}){
 return <figure className="gd-phone" aria-label={label}><div className="gd-phone-screen">{children}</div></figure>;
}

/** The parent home, drawn with the app's own look and sample data. */
function ParentScreen(){
 return <div className="gd-app">
  <p className="gd-app-cap">부모 모드</p>
  <p className="gd-app-title">자녀</p>
  <div className="gd-app-card gd-app-now">
   <div className="gd-ring" style={{'--p':'72%'} as React.CSSProperties}><b>3시간 36분</b><small>목표 5시간</small></div>
   <div><p className="gd-app-name">지민</p><p className="gd-app-live"><i/>지금 공부 중</p><p className="gd-app-sub">수학 · 1시간 12분째</p></div>
  </div>
  <div className="gd-app-card">
   <p className="gd-app-h">과목별 목표</p>
   {[['수학',90,'#A78BFA'],['영어',60,'#60A5FA'],['국어',35,'#F472B6']].map(([n,p,c])=><div key={n} className="gd-goal"><span>{n}</span><div><i style={{width:p+'%',background:c as string}}/></div><small>{p}%</small></div>)}
  </div>
  <div className="gd-app-card">
   <p className="gd-app-h">시간대별 학습</p>
   <div className="gd-hours">{hours.slice(6).map((m,i)=><i key={i} style={{height:Math.max(6,m/60*100)+'%',opacity:m?1:.25}}/>)}</div>
   <div className="gd-hours-axis"><span>06</span><span>12</span><span>18</span><span>24</span></div>
  </div>
  <div className="gd-app-card">
   <p className="gd-app-h">시간순 학습 기록</p>
   {[['20:10','수학','1시간 12분'],['18:40','영어','55분'],['15:00','국어','40분']].map(([t,s,d])=><div key={t} className="gd-rec"><span>{t}</span><b>{s}</b><small>{d}</small></div>)}
  </div>
 </div>;
}

/** The child's side of a LIVE request: nothing opens until they answer. */
function LiveScreen(){
 return <div className="gd-app gd-app-live-req">
  <div className="gd-sheet">
   <span className="gd-avatar">엄</span>
   <p className="gd-sheet-t">엄마님이 LIVE를 요청했어요</p>
   <p className="gd-sheet-s">영상만 · 소리 없음 · 녹화 안 함</p>
   <div className="gd-answers">
    <span><i className="no">✕</i>거절</span><span><i className="wait">✋</i>잠시만요</span><span><i className="yes">●</i>수락</span>
   </div>
   <small>0:24 안에 응답이 없으면 자동으로 끝나요</small>
  </div>
 </div>;
}

const steps=[
 ['설치하고 Google로 로그인','아래 버튼으로 보호자 휴대폰에 설치해요. iPhone은 Safari에서 웹앱으로 쓸 수 있어요.'],
 ['설정 › 보호자 › 자녀 추가','QR 코드와 6자리 코드가 나와요. 10분 동안 한 번만 쓸 수 있어요.'],
 ['자녀가 수락','자녀가 자기 앱에서 QR을 스캔하고, 공유되는 내용을 확인한 뒤 수락하면 연결돼요.'],
];
const faq=[
 ['설치할 때 경고가 나와요.','Play 스토어 밖에서 받은 앱이라 Android가 확인 창을 띄워요. “이 출처 허용”을 켜고, Play 프로텍트 창이 뜨면 세부정보 › 무시하고 설치를 눌러 주세요. 설치한 뒤에는 앱이 알아서 조용히 업데이트돼요.'],
 ['iPhone도 되나요?','네. Safari에서 stdgrid.vercel.app을 열고 공유 › 홈 화면에 추가를 누르면 앱처럼 쓸 수 있어요.'],
 ['자녀 앱과 같은 앱인가요?','같은 앱이에요. 자녀를 등록한 계정은 보호자 모드로 바뀌어 자녀 현황과 설정만 보여요. 자녀 기록은 보기만 할 수 있어요.'],
 ['연결을 끊을 수 있나요?','자녀와 보호자 누구든 설정에서 언제든 해제할 수 있어요.'],
];

export default function Guardians(){
 return <main className="gd">
  <header className="gd-top">
   <a className="gd-brand" href="/"><img src="/icon-192.png" alt="" width={26} height={26}/>StudyGrid</a>
   <span className="gd-by">by Hyunseung Yu</span>
  </header>

  <section className="gd-hero">
   <p className="gd-eyebrow">StudyGrid 보호자 모드</p>
   <h1>불<em>신</em>에서 <em>신</em>뢰로.</h1>
   <p className="gd-lede">“공부하고 있니?”라는 질문 대신,<br/>아이가 허락한 만큼 함께 보는 방법.</p>
  </section>

  <Reveal className="gd-block gd-gs">
   <span className="gd-ghost" aria-hidden>ㄱㅅ</span>
   <h2>감시가 아닌,<br/>관심입니다.</h2>
   <p className="gd-body">몰래 지켜보는 기능은 없어요. 연결도, LIVE도 모두 아이가 직접 수락해야 시작돼요.</p>
  </Reveal>

  <Reveal className="gd-block">
   <h2 className="gd-flow">관심은 적당한 긴장을 만듭니다.<span>→</span>적당한 긴장은 집중이 됩니다.</h2>
   <figure className="gd-curve">
    <svg viewBox="0 0 400 220" role="img" aria-label="긴장이 적당할 때 집중이 가장 높은 뒤집힌 U자 곡선">
     <defs><linearGradient id="gdc" x1="0" x2="1"><stop offset="0" stopColor="#71717A"/><stop offset=".5" stopColor="#C4B5FD"/><stop offset="1" stopColor="#71717A"/></linearGradient></defs>
     <line x1="30" y1="190" x2="390" y2="190" stroke="rgba(255,255,255,.18)"/><line x1="30" y1="190" x2="30" y2="14" stroke="rgba(255,255,255,.18)"/>
     <path d="M30 182 C 120 180, 150 30, 210 30 S 300 180, 390 182" fill="none" stroke="url(#gdc)" strokeWidth="4" strokeLinecap="round"/>
     <circle cx="210" cy="30" r="7" fill="#A78BFA"/><text x="210" y="16" textAnchor="middle" fill="#C4B5FD" fontSize="13" fontWeight="700">적당한 긴장</text>
     <text x="70" y="208" fill="#A1A1AA" fontSize="12">느슨함</text><text x="335" y="208" fill="#A1A1AA" fontSize="12">압박</text>
     <text x="16" y="110" fill="#A1A1AA" fontSize="12" transform="rotate(-90 16 110)" textAnchor="middle">집중</text>
    </svg>
    <figcaption>너무 느슨해도, 너무 조여도 집중은 떨어져요. 여키스–도슨 법칙(Yerkes &amp; Dodson, 1908).</figcaption>
   </figure>
  </Reveal>

  <Reveal className="gd-block gd-split">
   <div>
    <h2>믿음이 아닌,<br/>증거로.</h2>
    <p className="gd-en">Not faith. Facts.</p>
    <p className="gd-body">지금 공부 중인지, 오늘 몇 시간 했는지, 과목별 목표를 얼마나 채웠는지. 아이가 기록한 그대로, 보호자 휴대폰에서 확인해요.</p>
   </div>
   <Phone label="보호자 화면 예시"><ParentScreen/></Phone>
  </Reveal>

  <Reveal className="gd-block gd-split gd-flip">
   <div>
    <p className="gd-eyebrow">LIVE</p>
    <h2>No mic. No record.<br/><em>Only yes.</em></h2>
    <ul className="gd-list">
     <li><span>아이가 <b>수락</b>해야만 열려요. 거절하거나 “잠시만요”를 누를 수 있어요.</span></li>
     <li>영상만 보여요. 마이크는 아예 쓰지 않아요.</li>
     <li>녹화하거나 저장하지 않아요.</li>
     <li>요청은 아이마다 10분에 한 번만 보낼 수 있어요.</li>
    </ul>
   </div>
   <Phone label="LIVE 요청 화면 예시"><LiveScreen/></Phone>
  </Reveal>

  <Reveal className="gd-block">
   <h2>연결은 3단계.</h2>
   <ol className="gd-steps">{steps.map(([t,d],n)=><li key={t}><span>{n+1}</span><div><b>{t}</b><p>{d}</p></div></li>)}</ol>
  </Reveal>

  <Reveal className="gd-block">
   <h2>자주 묻는 질문</h2>
   <div className="gd-faq">{faq.map(([q,a])=><details key={q}><summary>{q}</summary><p>{a}</p></details>)}</div>
  </Reveal>

  <section className="gd-final">
   <h2>지금 시작해요.</h2>
   <Download/>
   <a className="gd-web" href="/">iPhone · PC는 웹앱으로 열기 ›</a>
  </section>

  <footer className="gd-foot">
   <p className="gd-sign">Designed and built by<br/>Hyunseung Yu in Seoul.</p>
   <p>© 2026 Hyunseung Yu</p>
  </footer>
 </main>;
}
