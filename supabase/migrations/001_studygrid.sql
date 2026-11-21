create table public.subjects (
 user_id uuid not null references auth.users on delete cascade,
 id text not null, name text not null check (length(name) between 1 and 40),
 color text not null check (color ~ '^#[0-9a-fA-F]{6}$'),
 primary key (user_id,id)
);
create table public.cells (
 user_id uuid not null references auth.users on delete cascade,
 day date not null, slot smallint not null check (slot between 0 and 287),
 subject text, updated_at bigint not null check(updated_at > 0),
 primary key(user_id,day,slot),
 foreign key(user_id,subject) references public.subjects(user_id,id)
);
alter table public.subjects enable row level security;
alter table public.cells enable row level security;
create policy own_subjects on public.subjects for all to authenticated using ((select auth.uid())=user_id) with check ((select auth.uid())=user_id);
create policy own_cells on public.cells for all to authenticated using ((select auth.uid())=user_id) with check ((select auth.uid())=user_id);
grant select,insert,update,delete on public.subjects,public.cells to authenticated;
-- SECURITY INVOKER: RLS also applies inside this function. Null subjects are deletion tombstones.
create function public.merge_cells(items jsonb) returns void language sql security invoker set search_path = '' as $$
 insert into public.cells(user_id,day,slot,subject,updated_at)
 select x.user_id,x.day,x.slot,x.subject,x.updated_at
 from jsonb_to_recordset(items) as x(user_id uuid,day date,slot smallint,subject text,updated_at bigint)
 on conflict(user_id,day,slot) do update set subject=excluded.subject,updated_at=excluded.updated_at
 where excluded.updated_at > public.cells.updated_at;
$$;
revoke all on function public.merge_cells(jsonb) from public,anon;
grant execute on function public.merge_cells(jsonb) to authenticated;
