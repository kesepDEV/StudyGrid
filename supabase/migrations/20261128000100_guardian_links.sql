begin;
-- A guardian (parent) can read a linked child's StudyGrid changes; nobody else's, and never write them.
create table public.guardian_links (
  guardian_id uuid not null references auth.users(id) on delete cascade,
  child_id uuid not null references auth.users(id) on delete cascade,
  guardian_name text not null default '',
  child_name text not null default '',
  created_at timestamptz not null default now(),
  primary key (guardian_id, child_id),
  check (guardian_id <> child_id)
);
create index guardian_links_child on public.guardian_links (child_id);
alter table public.guardian_links enable row level security;
revoke all on public.guardian_links from public, anon, authenticated;
grant select, delete on public.guardian_links to authenticated;
grant select, insert, update, delete on public.guardian_links to service_role;
create policy "either side reads the link" on public.guardian_links for select to authenticated
  using ((select auth.uid()) in (guardian_id, child_id));
create policy "either side removes the link" on public.guardian_links for delete to authenticated
  using ((select auth.uid()) in (guardian_id, child_id));

-- One-time 6-digit codes, only touched by the guardian Edge Function.
create table public.guardian_invites (
  code text primary key,
  guardian_id uuid not null references auth.users(id) on delete cascade,
  guardian_name text not null default '',
  expires_at timestamptz not null
);
alter table public.guardian_invites enable row level security;
revoke all on public.guardian_invites from public, anon, authenticated;
grant select, insert, update, delete on public.guardian_invites to service_role;

create policy "guardians read linked children" on public.studygrid_changes for select to authenticated
  using (exists (select 1 from public.guardian_links l where l.guardian_id = (select auth.uid()) and l.child_id = studygrid_changes.user_id));
commit;
