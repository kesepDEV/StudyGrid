begin;
-- FCM registration tokens per device. Written through the push Edge Function so a device that
-- changes accounts moves its token to the new account.
create table public.push_tokens (
  token text primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  platform text not null check (platform in ('android','web')),
  updated_at timestamptz not null default now()
);
create index push_tokens_user on public.push_tokens (user_id);
alter table public.push_tokens enable row level security;
revoke all on public.push_tokens from public, anon, authenticated;
grant select, insert, update, delete on public.push_tokens to authenticated;
grant select, insert, update, delete on public.push_tokens to service_role;
create policy "own tokens read" on public.push_tokens for select to authenticated using ((select auth.uid()) = user_id);
create policy "own tokens add" on public.push_tokens for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "own tokens move" on public.push_tokens for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "own tokens remove" on public.push_tokens for delete to authenticated using ((select auth.uid()) = user_id);
commit;
