begin;
-- LIVE: a guardian asks a linked child for a short one-way camera view. Rows are written only by the
-- live Edge Function; both sides read their own. SDP is exchanged here; video goes peer to peer.
create table public.live_requests (
  id uuid primary key default gen_random_uuid(),
  guardian_id uuid not null references auth.users(id) on delete cascade,
  child_id uuid not null references auth.users(id) on delete cascade,
  guardian_name text not null default '',
  state text not null default 'ringing' check (state in ('ringing','wait','accepted','live','declined','missed','ended')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  wait_until timestamptz,
  offer text,
  answer text,
  ended_by text
);
create index live_requests_pair on public.live_requests (guardian_id, child_id, created_at desc);
create index live_requests_child on public.live_requests (child_id, created_at desc);
alter table public.live_requests enable row level security;
revoke all on public.live_requests from public, anon, authenticated;
grant select on public.live_requests to authenticated;
grant select, insert, update, delete on public.live_requests to service_role;
create policy "both sides read their LIVE" on public.live_requests for select to authenticated
  using ((select auth.uid()) in (guardian_id, child_id));
commit;
