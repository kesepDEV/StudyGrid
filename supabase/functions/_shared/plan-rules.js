// One-line plan entry ("내일 7시 수학 2시간, 영어 단어 50개") read without any AI.
// Shared by the web app (runs offline) and the plan-parse Edge Function (Android and the AI fallback).
// The function keeps a byte-identical copy in supabase/functions/_shared/plan-rules.js; a test checks they match.

const WEEK = '월화수목금토일';
const KNUM = {한: 1, 두: 2, 세: 3, 네: 4, 다섯: 5, 여섯: 6};

const pad = n => String(n).padStart(2, '0');
const key = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const at = day => new Date(day + 'T12:00:00');
const add = (day, n) => { const d = at(day); d.setDate(d.getDate() + n); return key(d); };
/** Monday-based weekday, 0 = 월. */
const wd = day => (at(day).getDay() + 6) % 7;

/** Finds a date in `s`; returns [day, matchedText] or null. */
function findDay(s, today) {
 let m;
 if ((m = s.match(/(\d{1,2})\s*월\s*(\d{1,2})\s*일/))) {
  const t = at(today), d = new Date(t.getFullYear(), +m[1] - 1, +m[2], 12);
  if (d.getTime() < t.getTime() - 60 * 864e5) d.setFullYear(d.getFullYear() + 1);
  return d.getMonth() === +m[1] - 1 ? [key(d), m[0]] : null;
 }
 if ((m = s.match(/(?<![\d.])(\d{1,2})\/(\d{1,2})(?![\d/])/))) {
  const t = at(today), d = new Date(t.getFullYear(), +m[1] - 1, +m[2], 12);
  if (d.getTime() < t.getTime() - 60 * 864e5) d.setFullYear(d.getFullYear() + 1);
  return d.getMonth() === +m[1] - 1 ? [key(d), m[0]] : null;
 }
 if ((m = s.match(/(오늘|금일|내일|낼|모레|글피)/))) {
  return [add(today, {오늘: 0, 금일: 0, 내일: 1, 낼: 1, 모레: 2, 글피: 3}[m[1]]), m[0]];
 }
 if ((m = s.match(/(이번\s*주|다음\s*주|담주|다다음\s*주)?\s*(주말|([월화수목금토일])\s*요일)/))) {
  const target = m[2] === '주말' ? 5 : WEEK.indexOf(m[3]);
  const monday = add(today, -wd(today));
  if (m[1]) {
   const weeks = /다다음/.test(m[1]) ? 2 : /다음|담/.test(m[1]) ? 1 : 0;
   return [add(monday, weeks * 7 + target), m[0]];
  }
  // Bare weekday: the next one from today (today counts).
  return [add(today, (target - wd(today) + 7) % 7), m[0]];
 }
 if ((m = s.match(/(?<![\d월])(\d{1,2})\s*일(?!\s*(?:동안|간|치|분량))/))) {
  const t = at(today), n = +m[1];
  let d = new Date(t.getFullYear(), t.getMonth(), n, 12);
  if (n < t.getDate()) d = new Date(t.getFullYear(), t.getMonth() + 1, n, 12);
  return d.getDate() === n ? [key(d), m[0]] : null;
 }
 return null;
}

const MARK = /(오전|오후|아침|점심|저녁|밤|새벽|낮)?\s*/;
const CLOCK = new RegExp(MARK.source + /(\d{1,2})\s*(?::\s*(\d{2})|시(?!\s*간)\s*(?:(반)|(\d{1,2})\s*분)?)/.source, 'g');

function toMinutes(mark, h, m, day, today, now) {
 h = +h; m = +m || 0;
 if (h > 24 || m > 59) return null;
 if (/오후|저녁|밤|낮|점심/.test(mark || '') && h < 12) { if (!(mark === '낮' && h >= 11) && !(mark === '점심' && h >= 11)) h += 12; }
 else if (!mark && h >= 1 && h <= 6) h += 12; // "3시 수학": afternoon is far more likely than 3 a.m.
 else if (!mark && h < 12 && day === today && h * 60 + m < now) h += 12; // already past this morning → tonight
 if (h === 24 || (h === 12 && /밤|새벽/.test(mark || ''))) h = 0;
 return h * 60 + m;
}

/** Duration in minutes from text like "2시간 반", "1.5시간", "90분", "두 시간"; [minutes, matchedText][] */
function findDurations(s) {
 const out = [];
 const re = /(\d+(?:\.\d+)?|한|두|세|네|다섯|여섯|반)\s*시간\s*(?:(반)|(\d{1,2})\s*분)?|(?<![시\d:])(\d{1,3})\s*분(?!\s*의)/g;
 let m;
 while ((m = re.exec(s))) {
  if (m[4]) { out.push([+m[4], m[0]]); continue; }
  const h = m[1] === '반' ? 0.5 : KNUM[m[1]] ?? parseFloat(m[1]);
  out.push([Math.round(h * 60 + (m[2] ? 30 : +m[3] || 0)), m[0]]);
 }
 return out;
}

const TARGET = /(\d{1,5})\s*(문제|문항|쪽|페이지|p\b|장|강|개|단원|회)/i;

/** Splits "수학 2시간, 영어 30분 그리고 국어" into separate plans. */
const split = text => text.split(/\s*(?:[,，;\n]|\s그리고\s|\s그\s?다음(?:에)?\s|\s다음에\s)\s*/).map(x => x.trim()).filter(Boolean);

const STRIP = /^(에|에는|부터|까지|동안|정도|쯤|~|-|에서|하기|해야\s*함|할\s*것)$/;

/**
 * @param {string} text
 * @param {{today:string, day?:string, now?:number, subjects:{id:string,name:string}[], estimate?:number}} o
 *  today: local date 'YYYY-MM-DD'; day: date for lines that name none (the day open in the planner, default today);
 *  now: minutes since local midnight (to tell "8시" morning from evening)
 * @returns {{items:{title:string,subject:string|null,day:string,startTime:string,estimate:number,target:number}[], complete:boolean}}
 */
export function parsePlans(text, o) {
 const today = o.today, now = o.now ?? 0, base = o.estimate ?? 30;
 const subjects = [...o.subjects].filter(s => s.name).sort((a, b) => b.name.length - a.name.length);
 let carryDay = o.day || today;
 const items = [];
 for (const part of split(String(text || '').slice(0, 500))) {
  let rest = ' ' + part + ' ';
  const found = findDay(rest, today);
  const day = found ? found[0] : carryDay;
  if (found) { rest = rest.replace(found[1], ' '); carryDay = day; }

  // Times: "7시", "오후 3시 반", "19:30"; two of them with 부터/~ between make a range.
  const clocks = [...rest.matchAll(CLOCK)];
  let start = null, estimate = null;
  if (clocks.length) {
   const a = clocks[0];
   start = toMinutes(a[1], a[2], a[3] ?? (a[4] ? 30 : a[5]), day, today, now);
   const b = clocks[1];
   if (b && start !== null && /부터|~|-|에서/.test(rest.slice(a.index + a[0].length, b.index + 1))) {
    let end = toMinutes(b[1] || (start >= 720 && +b[2] < 12 ? '오후' : ''), b[2], b[3] ?? (b[4] ? 30 : b[5]), day, today, -1);
    if (end !== null && end <= start) end += 720;
    if (end !== null && end > start && end - start <= 720) estimate = end - start;
    rest = rest.replace(b[0], ' ');
   }
   rest = rest.replace(a[0], ' ');
  }
  const durations = findDurations(rest);
  if (durations.length && estimate === null) estimate = durations[0][0];
  for (const [, t] of durations) rest = rest.replace(t, ' ');

  const target = rest.match(TARGET);
  const lower = rest.toLowerCase();
  const subject = subjects.find(s => lower.includes(s.name.toLowerCase())) || null;

  let title = rest.split(/\s+/).filter(w => w && !STRIP.test(w)).join(' ')
   .replace(/\s*(?:부터|까지)\s*$/, '').replace(/^(?:에|부터)\s+/, '').trim();
  if (!title || (subject && title.toLowerCase() === subject.name.toLowerCase())) title = subject ? subject.name + ' 공부' : title;
  if (!title && !subject) continue;
  items.push({
   title: title.slice(0, 100),
   subject: subject ? subject.id : null,
   day,
   startTime: start === null ? '' : pad(Math.floor(start / 60)) + ':' + pad(start % 60),
   estimate: Math.min(1440, Math.max(5, estimate ?? base)),
   target: target ? Math.min(100000, +target[1]) : 0,
  });
 }
 return {items, complete: items.length > 0 && items.every(i => i.subject && i.title)};
}
