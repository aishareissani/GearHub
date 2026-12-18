-- Fix: confirming an early pickup moved pickup_date to today and raised "Gear sudah dibooking pada tanggal
-- tersebut" when another rental of the same gear already holds the days between today and the booked date.
-- confirm_rental_pickup now keeps the booked pickup date in that case.
-- Apply manually in the Supabase SQL Editor AFTER 20261212000000_gear_coordinates.sql.

create or replace function public.confirm_rental_pickup(
  p_client_id uuid,
  p_pickup_code text,
  p_pickup_date date default null
)
returns text
language plpgsql security definer set search_path = '' as $$
declare
  v_gear_owner uuid;
  v_rental public.rentals%rowtype;
  v_handoff public.rental_handoffs%rowtype;
  v_avail_from date;
  v_target_pickup date;
begin
  select *
    into v_rental
    from public.rentals
   where client_id = p_client_id
     and user_id = auth.uid()
     and not deleted;

  if not found then
    raise exception 'Data sewa tidak ditemukan';
  end if;

  select *
    into v_handoff
    from public.rental_handoffs
   where rental_client_id = p_client_id;

  -- Idempotent retry: if this rental is already BERLANGSUNG and verified with the same code, succeed.
  if coalesce(v_rental.status, 'MENUNGGU') = 'BERLANGSUNG'
     and v_handoff.rental_client_id is not null
     and v_handoff.verified_at is not null
     and trim(coalesce(p_pickup_code, '')) = v_handoff.pickup_code then
    return null;
  end if;

  if coalesce(v_rental.status, 'MENUNGGU') <> 'MENUNGGU' then
    raise exception 'Sewa ini tidak dalam status menunggu pengambilan';
  end if;

  select g.owner_id into v_gear_owner from public.gears g where g.id = v_rental.gear_id;
  if v_gear_owner is not null and v_handoff.rental_client_id is null then
    raise exception 'Kode serah-terima belum tersedia untuk sewa ini';
  end if;

  if v_handoff.rental_client_id is not null then
    if v_handoff.failed_attempts >= 5
       and v_handoff.last_failed_at > now() - interval '15 minutes' then
      return 'Kode serah-terima salah terlalu sering. Coba lagi dalam 15 menit.';
    end if;
    if trim(coalesce(p_pickup_code, '')) <> v_handoff.pickup_code then
      update public.rental_handoffs
         set failed_attempts = case
               when last_failed_at is null or last_failed_at <= now() - interval '15 minutes' then 1
               else failed_attempts + 1
             end,
             last_failed_at = now()
       where rental_client_id = p_client_id;
      return 'Kode serah-terima salah. Minta kode 6 digit dari pemilik gear.';
    end if;
    update public.rental_handoffs
       set verified_at = now(),
           verified_by = auth.uid(),
           failed_attempts = 0,
           last_failed_at = null
     where rental_client_id = p_client_id;
  end if;

  select g.available_from into v_avail_from from public.gears g where g.id = v_rental.gear_id;
  v_target_pickup := least(v_rental.pickup_date, coalesce(p_pickup_date, current_date));
  if v_avail_from is not null and v_target_pickup < v_avail_from then
    v_target_pickup := v_rental.pickup_date;
  end if;
  -- Early pickup only moves the start date when no other booking of this gear occupies the extra days;
  -- otherwise keep the booked date instead of failing the handoff on bookings_no_overlap.
  if v_target_pickup < v_rental.pickup_date and exists (
    select 1
      from public.bookings b
     where b.gear_id = v_rental.gear_id
       and b.rental_id is distinct from v_rental.id
       and b.start_date < v_rental.pickup_date
       and b.end_date >= v_target_pickup
  ) then
    v_target_pickup := v_rental.pickup_date;
  end if;

  perform set_config('gearhub.pickup_verified', '1', true);
  update public.rentals
     set status = 'BERLANGSUNG',
         pickup_date = v_target_pickup,
         updated_at = now()
   where client_id = p_client_id
     and user_id = auth.uid();
  perform set_config('gearhub.pickup_verified', '', true);
  return null;
end;
$$;

revoke all on function public.confirm_rental_pickup(uuid, text, date) from public, anon;
grant execute on function public.confirm_rental_pickup(uuid, text, date) to authenticated;
