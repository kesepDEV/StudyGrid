import type {Store,Subject,Cell} from '../apps/web/lib/model';
import type {Plan,AmbientSettings} from '../apps/web/app/planner';
export type Session={id:string;subject:string;plan:string|null;spans:[number,number][]};
export type Link={etag?:string;state?:"linked"|"deleted";plan:string;calendar:string;event:string;start:number;end:number;updatedAt:number};
export type Data={subjects:Subject[];plans:Plan[];goals:Record<string,number>;sessions:Session[];manualRecords:Cell[];calendarLinks:Link[];settings:AmbientSettings};
export type Backup={format:string;schemaVersion:number;sourcePlatform:string;exportedAt:string;data:Data};
export function restoreBackup(a:Backup,b:Backup,replace:boolean):Data;
