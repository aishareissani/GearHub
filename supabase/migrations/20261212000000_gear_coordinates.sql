-- Persists the owner's GPS position per gear so renters measure distance to the real pickup point.
-- Nullable: gears published without GPS fall back to the area centroid on the client.
-- Apply manually in the Supabase SQL Editor before shipping the app build that sends these columns.

alter table public.gears
  add column if not exists latitude double precision,
  add column if not exists longitude double precision;
