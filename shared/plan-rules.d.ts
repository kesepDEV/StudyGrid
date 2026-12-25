export type ParsedPlan={title:string;subject:string|null;day:string;startTime:string;estimate:number;target:number};
export function parsePlans(text:string,o:{today:string;day?:string;now?:number;subjects:{id:string;name:string}[];estimate?:number}):{items:ParsedPlan[];complete:boolean};
