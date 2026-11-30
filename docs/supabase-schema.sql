-- centroid-finder jobs table
-- Run this in the Supabase SQL editor after S-0 stage 1 (the project exists and
-- the keys are in .env). This is S-0 stage 2 from TASKS.md.
--
-- The server connects with the service-role key and always filters by the
-- verified user id from the auth middleware (B-A1). Row level security is a
-- second layer: a misconfigured query cannot leak another user's rows.

create table if not exists public.jobs (
  id            uuid          primary key,
  user_id       uuid          null references auth.users(id) on delete set null,
  filename      text          not null,
  target_color  text          not null,
  threshold     int           not null,
  status        text          not null check (status in ('processing', 'done', 'error')),
  result        text          null,
  error         text          null,
  created_at    timestamptz   not null default now(),
  updated_at    timestamptz   not null default now()
);

-- Keep updated_at current on every update
create or replace function public.set_updated_at()
returns trigger language plpgsql as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists jobs_updated_at on public.jobs;
create trigger jobs_updated_at
  before update on public.jobs
  for each row execute procedure public.set_updated_at();

-- Row level security
-- The service-role key bypasses RLS automatically in Supabase, so the server
-- can always read and write any row. RLS applies to the anon and authenticated
-- roles only (i.e. if the frontend ever queries directly).
alter table public.jobs enable row level security;

-- Signed-in users may read their own rows
create policy "users can read own jobs"
  on public.jobs
  for select
  using (auth.uid() = user_id);

-- Only the backend (service role) inserts and updates rows
-- No insert/update/delete policies are needed for authenticated users.
