-- Security review (2026-12-24).
-- Guardian codes: attempts per account, so a 6-digit code can't be brute-forced (checked by the guardian function).
create table if not exists public.guardian_attempts(
  user_id uuid not null references auth.users(id) on delete cascade,
  at timestamptz not null default now()
);
create index if not exists guardian_attempts_user_at on public.guardian_attempts(user_id, at);
alter table public.guardian_attempts enable row level security;
revoke all on public.guardian_attempts from anon, authenticated;

-- Trigger-only function: nobody needs to call it directly.
revoke execute on function public.studygrid_touch_updated_at() from public, anon, authenticated;

-- The first schema's per-type tables (empty since sync moved to studygrid_changes): no client access any more.
revoke all on public.studygrid_goals, public.studygrid_manual_records, public.studygrid_plans, public.studygrid_profiles,
  public.studygrid_progress, public.studygrid_sessions, public.studygrid_subjects from anon, authenticated;
