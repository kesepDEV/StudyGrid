-- Push guardians when a linked child starts a focus session.
-- Every start appends a focus-presence row (kind 'workbook') to studygrid_changes; this trigger hands the row's
-- key to the study-alert Edge Function through pg_net. The function re-reads the row itself, so the call needs no secret.
create extension if not exists pg_net with schema extensions;

-- One alert per focus session: the function inserts here first and only pushes when the insert is new.
create table if not exists public.study_alerts (
  user_id uuid not null,
  session_key text not null,
  created_at timestamptz not null default now(),
  primary key (user_id, session_key)
);
alter table public.study_alerts enable row level security;
grant select, insert, delete on public.study_alerts to service_role;

create schema if not exists private;
create or replace function private.notify_study_start() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  perform net.http_post(
    url := 'https://qexmwbgaeoheojtwdqwc.supabase.co/functions/v1/study-alert',
    body := jsonb_build_object('user_id', new.user_id, 'change_id', new.change_id),
    headers := '{"Content-Type":"application/json"}'::jsonb
  );
  return new;
end $$;
revoke all on function private.notify_study_start() from public;

drop trigger if exists study_start_alert on public.studygrid_changes;
create trigger study_start_alert after insert on public.studygrid_changes
for each row when (new.kind = 'workbook' and new.entity_id = 'focus-presence' and new.payload->>'state' = 'running')
execute function private.notify_study_start();

-- study-alert re-reads the presence row and the subject name with the service role.
grant select on public.studygrid_changes to service_role;
