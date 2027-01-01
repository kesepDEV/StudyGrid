-- Clients ask for the newest change before reading the whole history, so that lookup needs its own index.
create index if not exists studygrid_changes_user_received on public.studygrid_changes(user_id, received_at desc);
-- Foreign keys without an index (performance advisor).
create index if not exists feedback_user on public.feedback(user_id);
create index if not exists guardian_invites_guardian on public.guardian_invites(guardian_id);
-- auth.uid() once per statement instead of once per row.
alter policy "send feedback" on public.feedback with check (user_id is not distinct from (select auth.uid()));
