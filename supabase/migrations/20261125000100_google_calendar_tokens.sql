begin;
-- Google Calendar refresh tokens, readable and writable only by the google-calendar
-- Edge Function (secret key). Browsers never see the refresh token.
create table public.google_calendar_tokens (
  user_id uuid primary key references auth.users(id) on delete cascade,
  refresh_token text not null,
  scope text not null default '',
  updated_at timestamptz not null default now()
);
alter table public.google_calendar_tokens enable row level security;
revoke all on public.google_calendar_tokens from public, anon, authenticated;
-- The project grants no table privileges to service_role by default; the Edge Function needs them.
grant select, insert, update, delete on public.google_calendar_tokens to service_role;
commit;
