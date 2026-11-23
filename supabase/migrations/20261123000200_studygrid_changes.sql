begin;
-- Each queued edit keeps its own UUID across retries. Concurrent edits survive
-- as separate revisions, including edits concurrent with a deletion.
create table public.studygrid_changes (
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  change_id uuid not null,
  kind text not null check (kind in ('subject','record','session','plan','goal','workbook','setting')),
  entity_id text not null check (length(entity_id) between 1 and 512),
  parent_ids uuid[] not null default '{}',
  modified_at timestamptz not null,
  received_at timestamptz not null default clock_timestamp(),
  deleted boolean not null default false,
  payload jsonb,
  primary key (user_id, change_id),
  check ((deleted and payload is null) or
         (not deleted and payload is not null and jsonb_typeof(payload) = 'object'))
);
alter table public.studygrid_changes enable row level security;
revoke all on public.studygrid_changes from public, anon, authenticated;
grant select on public.studygrid_changes to authenticated;
grant insert(change_id,kind,entity_id,parent_ids,modified_at,deleted,payload)
  on public.studygrid_changes to authenticated;
create policy read_own_changes on public.studygrid_changes for select
  to authenticated using (user_id = (select auth.uid()));
create policy append_own_changes on public.studygrid_changes for insert
  to authenticated with check (user_id = (select auth.uid()));
create index studygrid_changes_entity on public.studygrid_changes(user_id,kind,entity_id);
commit;
