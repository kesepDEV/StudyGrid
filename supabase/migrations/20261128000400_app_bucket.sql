-- Public bucket for silent in-app updates: StudyGrid-<versionCode>.apk and latest.json, written only by the
-- app-release Edge Function (service role). Anyone can download; nobody else can write (no storage policies).
insert into storage.buckets (id, name, public, file_size_limit)
values ('app', 'app', true, 104857600)
on conflict (id) do update set public = true, file_size_limit = 104857600;
