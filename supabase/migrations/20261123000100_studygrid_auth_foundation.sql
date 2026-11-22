begin;
set local search_path = public, pg_catalog;
set local timezone = 'UTC';

create function public.studygrid_touch_updated_at() returns trigger
language plpgsql set search_path = '' as $$
begin
  new.updated_at := clock_timestamp();
  return new;
end;
$$;

create table public.studygrid_profiles (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  display_name text,
  avatar_url text,
  unique(user_id)
);
alter table public.studygrid_profiles enable row level security;
revoke all on public.studygrid_profiles from anon, authenticated;
grant select, insert, update, delete on public.studygrid_profiles to authenticated;
create policy owner_select on public.studygrid_profiles for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_profiles for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_profiles for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_profiles for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_profiles_cursor on public.studygrid_profiles(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_profiles
for each row execute function public.studygrid_touch_updated_at();

create table public.studygrid_subjects (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  name text not null,
  color text not null check (color ~ '^#[0-9A-Fa-f]{6}$'),
  archived boolean not null default false
);
alter table public.studygrid_subjects enable row level security;
revoke all on public.studygrid_subjects from anon, authenticated;
grant select, insert, update, delete on public.studygrid_subjects to authenticated;
create policy owner_select on public.studygrid_subjects for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_subjects for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_subjects for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_subjects for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_subjects_cursor on public.studygrid_subjects(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_subjects
for each row execute function public.studygrid_touch_updated_at();

create table public.studygrid_plans (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  subject_id uuid not null,
  day date not null,
  title text not null,
  estimated_minutes integer not null check (estimated_minutes > 0),
  done boolean not null default false,
  carried_from date,
  foreign key(user_id,subject_id) references studygrid_subjects(user_id,id)
);
alter table public.studygrid_plans enable row level security;
revoke all on public.studygrid_plans from anon, authenticated;
grant select, insert, update, delete on public.studygrid_plans to authenticated;
create policy owner_select on public.studygrid_plans for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_plans for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_plans for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_plans for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_plans_cursor on public.studygrid_plans(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_plans
for each row execute function public.studygrid_touch_updated_at();

create table public.studygrid_goals (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  subject_id uuid not null,
  target_minutes integer not null check (target_minutes between 0 and 1440),
  unique(user_id,subject_id),
  foreign key(user_id,subject_id) references studygrid_subjects(user_id,id)
);
alter table public.studygrid_goals enable row level security;
revoke all on public.studygrid_goals from anon, authenticated;
grant select, insert, update, delete on public.studygrid_goals to authenticated;
create policy owner_select on public.studygrid_goals for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_goals for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_goals for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_goals for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_goals_cursor on public.studygrid_goals(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_goals
for each row execute function public.studygrid_touch_updated_at();

create table public.studygrid_progress (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  plan_id uuid not null,
  completed_units integer not null default 0,
  target_units integer not null,
  check(completed_units between 0 and target_units),
  unique(user_id,plan_id),
  foreign key(user_id,plan_id) references studygrid_plans(user_id,id)
);
alter table public.studygrid_progress enable row level security;
revoke all on public.studygrid_progress from anon, authenticated;
grant select, insert, update, delete on public.studygrid_progress to authenticated;
create policy owner_select on public.studygrid_progress for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_progress for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_progress for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_progress for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_progress_cursor on public.studygrid_progress(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_progress
for each row execute function public.studygrid_touch_updated_at();

create table public.studygrid_sessions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  subject_id uuid not null,
  plan_id uuid,
  session_id uuid not null,
  started_at timestamptz(3) not null,
  ended_at timestamptz(3) not null, check (ended_at > started_at),
  foreign key(user_id,subject_id) references studygrid_subjects(user_id,id),
  foreign key(user_id,plan_id) references studygrid_plans(user_id,id)
);
alter table public.studygrid_sessions enable row level security;
revoke all on public.studygrid_sessions from anon, authenticated;
grant select, insert, update, delete on public.studygrid_sessions to authenticated;
create policy owner_select on public.studygrid_sessions for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_sessions for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_sessions for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_sessions for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_sessions_cursor on public.studygrid_sessions(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_sessions
for each row execute function public.studygrid_touch_updated_at();

create table public.studygrid_manual_records (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  updated_at timestamptz not null default clock_timestamp(),
  deleted_at timestamptz,
  unique(user_id,id),
  subject_id uuid,
  day date not null,
  slot smallint not null check(slot between 0 and 287),
  unique(user_id,day,slot),
  foreign key(user_id,subject_id) references studygrid_subjects(user_id,id)
);
alter table public.studygrid_manual_records enable row level security;
revoke all on public.studygrid_manual_records from anon, authenticated;
grant select, insert, update, delete on public.studygrid_manual_records to authenticated;
create policy owner_select on public.studygrid_manual_records for select to authenticated using ((select auth.uid()) = user_id);
create policy owner_insert on public.studygrid_manual_records for insert to authenticated with check ((select auth.uid()) = user_id);
create policy owner_update on public.studygrid_manual_records for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy owner_delete on public.studygrid_manual_records for delete to authenticated using ((select auth.uid()) = user_id);
create index studygrid_manual_records_cursor on public.studygrid_manual_records(user_id, updated_at, id);
create trigger set_updated_at before insert or update on public.studygrid_manual_records
for each row execute function public.studygrid_touch_updated_at();

commit;
