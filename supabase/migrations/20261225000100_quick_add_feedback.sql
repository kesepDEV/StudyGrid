-- plan-parse: one row per AI call, to cap each account at 40 a day. Service role only.
create table if not exists public.ai_requests(
 user_id uuid not null references auth.users(id) on delete cascade,
 at timestamptz not null default now()
);
create index if not exists ai_requests_user_at on public.ai_requests(user_id, at);
alter table public.ai_requests enable row level security;
revoke all on public.ai_requests from anon, authenticated;
grant select, insert, delete on public.ai_requests to service_role;

-- Tester feedback from the app. Anyone may send (testers may not be signed in); nobody can read it back
-- through the API. Signed-in senders are recorded as themselves.
create table if not exists public.feedback(
 id bigint generated always as identity primary key,
 user_id uuid references auth.users(id) on delete set null default auth.uid(),
 message text not null check (char_length(message) between 1 and 2000),
 platform text not null check (platform in ('web','android','ipad')),
 version text check (char_length(version) <= 20),
 created_at timestamptz not null default now()
);
alter table public.feedback enable row level security;
revoke all on public.feedback from anon, authenticated;
grant insert (message, platform, version) on public.feedback to anon, authenticated;
create policy "send feedback" on public.feedback for insert to anon, authenticated
 with check (user_id is not distinct from auth.uid());
grant select, delete on public.feedback to service_role;
