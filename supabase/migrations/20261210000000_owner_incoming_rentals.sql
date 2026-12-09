-- Gear owners can read rentals made on their gear, so the Activity "Disewakan" tab can list them.
-- Read-only: update/delete policies stay limited to the renter (user_id = auth.uid()).
drop policy if exists "owners read rentals of their gear" on public.rentals;
create policy "owners read rentals of their gear" on public.rentals
  for select to authenticated
  using (
    exists (
      select 1 from public.gears g
      where g.id = rentals.gear_id
        and g.owner_id = auth.uid()
    )
  );

-- Renter display name for the owner's view. The server fills it from auth metadata, so the app
-- never writes it and older app builds keep syncing unchanged.
alter table public.rentals add column if not exists renter_name text;

create or replace function public.set_rental_renter_name() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  select coalesce(nullif(trim(u.raw_user_meta_data ->> 'name'), ''), split_part(u.email, '@', 1))
    into new.renter_name
    from auth.users u
   where u.id = new.user_id;
  return new;
end;
$$;

drop trigger if exists set_rental_renter_name on public.rentals;
create trigger set_rental_renter_name
  before insert or update of user_id on public.rentals
  for each row execute function public.set_rental_renter_name();

update public.rentals r
   set renter_name = coalesce(nullif(trim(u.raw_user_meta_data ->> 'name'), ''), split_part(u.email, '@', 1))
  from auth.users u
 where u.id = r.user_id
   and r.renter_name is null;

-- Owner confirmation of a return. The renter's return check proposes the deposit settlement and
-- marks the rental PENDING; the owner then approves it or disputes it through owner_review_return.
alter table public.rentals add column if not exists owner_review text
  check (owner_review is null or owner_review in ('PENDING', 'APPROVED', 'DISPUTED'));

create or replace function public.guard_owner_review() returns trigger
language plpgsql set search_path = '' as $$
begin
  -- A reviewed return is final: a late renter upsert must not overwrite the owner's decision.
  if tg_op = 'UPDATE' and old.owner_review in ('APPROVED', 'DISPUTED') then
    new.owner_review := old.owner_review;
    new.deposit_status := old.deposit_status;
    new.return_notes := old.return_notes;
  end if;
  if new.status = 'SELESAI' and new.deposit_status is not null and new.owner_review is null then
    new.owner_review := 'PENDING';
  end if;
  return new;
end;
$$;

drop trigger if exists guard_owner_review on public.rentals;
create trigger guard_owner_review
  before insert or update on public.rentals
  for each row execute function public.guard_owner_review();

create or replace function public.owner_review_return(p_client_id uuid, p_approve boolean, p_note text default null)
returns void
language plpgsql security definer set search_path = '' as $$
begin
  update public.rentals r
     set owner_review = case when p_approve then 'APPROVED' else 'DISPUTED' end,
         deposit_status = case when p_approve then r.deposit_status else 'DISPUTED' end,
         return_notes = case
           when p_approve then r.return_notes
           else concat_ws(E'\n\n', r.return_notes,
                 'Disanggah pemilik: ' || coalesce(nullif(trim(p_note), ''), 'Kondisi gear tidak sesuai laporan penyewa.'))
         end,
         updated_at = now()
   where r.client_id = p_client_id
     and r.owner_review = 'PENDING'
     and exists (
       select 1 from public.gears g
        where g.id = r.gear_id and g.owner_id = auth.uid()
     );
  if not found then
    raise exception 'Pengembalian ini tidak bisa dikonfirmasi';
  end if;
end;
$$;

revoke all on function public.owner_review_return(uuid, boolean, text) from public, anon;
grant execute on function public.owner_review_return(uuid, boolean, text) to authenticated;
