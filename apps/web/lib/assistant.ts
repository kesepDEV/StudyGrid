/**
 * The assistant's line under the title (and on the widgets): by the hour, today's goal, what is next and whether a
 * session is running. The pick holds for half an hour. Same rules as Android TodayGlance.line and the iPad widgets.
 */
export type LineInput={now:number;minutes:number;goal:number;running?:{subject:string;paused?:boolean;elapsedMinutes:number}|null;next?:{time?:number;title:string}|null};
const hm=(m:number)=>m>=60?(m%60?`${Math.floor(m/60)}시간 ${m%60}분`:`${Math.floor(m/60)}시간`):`${m}분`;
const clock=(t:number)=>{const d=new Date(t);return String(d.getHours()).padStart(2,'0')+':'+String(d.getMinutes()).padStart(2,'0')};
export function assistantLine({now,minutes,goal,running,next}:LineInput):string{
 const d=new Date(now),h=d.getHours();
 const end=new Date(d);end.setHours(24,0,0,0);const dayLeft=Math.max(0,Math.floor((end.getTime()-now)/60000));
 const goalLeft=Math.max(0,goal-minutes);
 const soon=next?.time!==undefined&&next.time-now>=0&&next.time-now<=45*60000;
 let pool:string[];
 if(running?.paused)pool=['잠깐 쉬는 중이에요. 다시 시작할 땐 천천히.','쉬는 것도 계획이에요. 5분 뒤에 이어가요.'];
 else if(running)pool=[`${running.subject} 집중 중. 이 흐름 그대로 가요.`,'지금 잘 되고 있어요. 물 한 잔은 챙겨요.',`${running.subject} ${hm(running.elapsedMinutes)}째예요. 끝나면 5분 쉬어요.`];
 else if(soon&&next)pool=[`곧 ${clock(next.time!)} ${next.title}. 미리 준비해둘까요?`,`${clock(next.time!)} ${next.title}까지 조금 남았어요. 짧게 복습 하나?`];
 else if(goal>0&&goalLeft===0&&h>=12)pool=['오늘 목표 달성! 남은 시간은 여유 있게.','목표 끝냈어요. 오늘은 가볍게 복습만 해도 충분해요.'];
 else if(h<5)pool=['늦었어요. 오늘은 여기까지 하고 자요.','잠도 공부예요. 내일 아침에 이어가요.'];
 else if(h<9)pool=['좋은 아침이에요. 첫 블록은 가볍게 시작해요.','아침 머리가 제일 맑아요. 어려운 과목 먼저 해볼까요?'];
 else if(h<12)pool=['오전이 아직 남았어요. 한 블록 더 할 수 있어요.','점심 전에 한 과목 끝내볼까요?'];
 else if(h<14)pool=['점심 지났어요. 오후 첫 블록 시작해볼까요?','식곤증 오기 전에 가벼운 과목부터 해요.'];
 else if(h<18)pool=['오후가 길어요. '+(next?`${next.title} 한 블록이면 딱이에요.`:'한 블록이면 딱이에요.'),'하루의 절반이 지났어요. 남은 시간 충분해요.'];
 else if(h<21)pool=goalLeft>0?[`저녁이에요. 오늘 목표까지 ${hm(goalLeft)} 남았어요.`,'저녁 먹고 한 번 더 집중해봐요.']:['저녁이에요. 오늘 한 만큼 잘하고 있어요.','저녁엔 복습이 잘 들어가요.'];
 else if(h<23)pool=goalLeft>0&&goalLeft<=dayLeft-60?[`목표까지 ${hm(goalLeft)}. 오늘 안에 충분히 끝나요.`,'조금만 더 하면 오늘 목표예요.']:goalLeft>0?['목표는 내일로 넘겨도 괜찮아요. 오늘 한 만큼 잘했어요.','남은 건 내일 계획에 옮겨둘까요?']:['오늘 정말 잘했어요. 이제 정리할 시간.','오늘 기록 한 번 보고 마무리해요.'];
 else pool=['오늘 수고했어요. 내일 계획만 잡고 자요.',`자정까지 ${hm(dayLeft)}. 오늘은 여기서 마무리해요.`];
 return pool[Math.floor(now/1800000)%pool.length];
}
