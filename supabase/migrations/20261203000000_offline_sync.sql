-- Offline-first sync metadata, full CRUD RLS policies, and booking lifecycle sync.
-- Apply manually in the Supabase SQL Editor (do not push automatically).

-- 1. Extend public.gears for idempotent upsert (client_id), LWW conflict resolution (updated_at), and tombstones (deleted).
alter table public.gears
  add column if not exists client_id uuid not null default gen_random_uuid(),
  add column if not exists updated_at timestamptz not null default now(),
  add column if not exists deleted boolean not null default false;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'gears_client_id_key'
  ) then
    alter table public.gears add constraint gears_client_id_key unique (client_id);
  end if;
end $$;

create index if not exists gears_updated_at_idx on public.gears (updated_at);

-- 2. Extend public.rentals for idempotent upsert, persisted status updates, LWW, and tombstones.
alter table public.rentals
  add column if not exists client_id uuid not null default gen_random_uuid(),
  add column if not exists status text check (status is null or status in ('MENUNGGU', 'BERLANGSUNG', 'SELESAI', 'DIBATALKAN')),
  add column if not exists updated_at timestamptz not null default now(),
  add column if not exists deleted boolean not null default false;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'rentals_client_id_key'
  ) then
    alter table public.rentals add constraint rentals_client_id_key unique (client_id);
  end if;
end $$;

create index if not exists rentals_updated_at_idx on public.rentals (updated_at);

-- 3. RLS policies for full CRUD (update & delete restricted to owner / renter auth.uid()).
drop policy if exists "owners update own gear" on public.gears;
create policy "owners update own gear" on public.gears
  for update to authenticated
  using (owner_id = auth.uid())
  with check (owner_id = auth.uid());

drop policy if exists "owners delete own gear" on public.gears;
create policy "owners delete own gear" on public.gears
  for delete to authenticated
  using (owner_id = auth.uid());

drop policy if exists "users update own rentals" on public.rentals;
create policy "users update own rentals" on public.rentals
  for update to authenticated
  using (user_id = auth.uid())
  with check (user_id = auth.uid());

drop policy if exists "users delete own rentals" on public.rentals;
create policy "users delete own rentals" on public.rentals
  for delete to authenticated
  using (user_id = auth.uid());

-- 4. Keep bookings consistent when rentals are created, cancelled, or deleted.
create or replace function public.book_rental() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if new.deleted or new.status = 'DIBATALKAN' then
    return new;
  end if;

  if exists (
    select 1 from public.bookings b
    where b.gear_id = new.gear_id
      and b.start_date <= new.return_date
      and b.end_date >= new.pickup_date
  ) then
    raise exception 'Gear sudah dibooking pada tanggal tersebut';
  end if;

  insert into public.bookings (gear_id, start_date, end_date)
  values (new.gear_id, new.pickup_date, new.return_date);
  return new;
end;
$$;

create or replace function public.release_rental_booking() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'DELETE' then
    delete from public.bookings
    where gear_id = old.gear_id
      and start_date = old.pickup_date
      and end_date = old.return_date;
    return old;
  end if;

  if new.deleted or new.status = 'DIBATALKAN' then
    delete from public.bookings
    where gear_id = old.gear_id
      and start_date = old.pickup_date
      and end_date = old.return_date;
  end if;
  return new;
end;
$$;

drop trigger if exists rentals_release_booking on public.rentals;
create trigger rentals_release_booking
  after update or delete on public.rentals
  for each row execute function public.release_rental_booking();
