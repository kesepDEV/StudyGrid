const pad=(n:number)=>String(n).padStart(2,'0');
/** 4357 → "1:12:37", 95 → "1:35". */
export function stopwatch(seconds:number){const h=Math.floor(seconds/3600),m=Math.floor(seconds%3600/60),s=seconds%60;return h?`${h}:${pad(m)}:${pad(s)}`:`${m}:${pad(s)}`}
/** Whether the first-run tutorial was finished (kept apart from Onboarding so the tutorial itself loads on demand). */
export const onboarded=()=>{try{return !!JSON.parse(localStorage.getItem('studygrid-onboarding')||'{}').done}catch{return false}};
