-- Weekly report push every Sunday 21:00 KST (12:00 UTC). The job leaves a one-time token in report_runs and
-- calls the weekly-report function with it, so outside calls cannot trigger a run.
create extension if not exists pg_cron;
create extension if not exists pg_net with schema extensions;

create table if not exists public.report_runs (
  token uuid primary key default gen_random_uuid(),
  created_at timestamptz not null default now()
);
alter table public.report_runs enable row level security;
grant select, delete on public.report_runs to service_role;

create schema if not exists private;
create or replace function private.run_weekly_report(dry boolean default false) returns bigint
language plpgsql security definer set search_path = '' as $$
declare t uuid;
begin
  insert into public.report_runs default values returning token into t;
  return net.http_post(
    url := 'https://qexmwbgaeoheojtwdqwc.supabase.co/functions/v1/weekly-report',
    body := jsonb_build_object('token', t, 'dry', dry),
    headers := '{"Content-Type":"application/json"}'::jsonb,
    timeout_milliseconds := 60000
  );
end $$;
revoke all on function private.run_weekly_report(boolean) from public;

select cron.unschedule('studygrid-weekly-report') where exists (select 1 from cron.job where jobname = 'studygrid-weekly-report');
select cron.schedule('studygrid-weekly-report', '0 12 * * 0', 'select private.run_weekly_report()');
