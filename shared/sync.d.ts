import type {Data} from './backup';
export type Change={change_id:string;kind:string;entity_id:string;parent_ids:string[];modified_at:string;deleted:boolean;payload:unknown};
export type Journal={pending?:Change[];base?:object;heads?:object};
export function collect(data:Data,j:Journal,id:()=>string):Journal;
export function reconcile(data:Data,events:Change[]):{data:Data;journal:Journal};
