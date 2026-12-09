-- Deposit always comes from Saldo GearHub: every booking needs at least Rp100.000 Saldo for the deposit.
-- Saldo payments (payment_method_id = 1) still debit the full total; QRIS/VA (simulated external) pay rent
-- and service fee outside and only the deposit is debited. Deposit refunds and damage compensation are
-- posted only when that deposit was actually debited, closing the "pay externally, refund to Saldo" hole.
-- Apply manually in the Supabase SQL Editor AFTER 20261211000002_backfill_wallet_ledger.sql.

create or replace function public.book_rental() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  v_owner_id uuid;
  v_gear_name text;
  v_price_per_day integer;
  v_avail_from date;
  v_avail_until date;
  v_days integer;
  v_total integer;
  v_balance integer;
begin
  if new.deleted or new.status = 'DIBATALKAN' then
    return new;
  end if;

  select g.owner_id, g.name, g.price_per_day, g.available_from, g.available_until
    into v_owner_id, v_gear_name, v_price_per_day, v_avail_from, v_avail_until
    from public.gears g
   where g.id = new.gear_id
     and not g.deleted;

  if not found then
    raise exception 'Gear tidak ditemukan atau sudah dihapus';
  end if;

  if v_owner_id is not null and v_owner_id = new.user_id then
    raise exception 'Kamu tidak bisa menyewa gear milikmu sendiri';
  end if;

  if new.pickup_date < v_avail_from or new.return_date > v_avail_until then
    raise exception 'Tanggal sewa di luar jadwal ketersediaan gear';
  end if;

  -- Atomic calendar reservation backed by EXCLUDE USING gist (bookings_no_overlap).
  begin
    insert into public.bookings (gear_id, start_date, end_date, rental_id)
    values (new.gear_id, new.pickup_date, new.return_date, new.id);
  exception
    when exclusion_violation then
      raise exception 'Gear sudah dibooking pada tanggal tersebut';
  end;

  -- Saldo GearHub always funds the Rp100.000 deposit. payment_method_id = 1 pays the whole total from
  -- Saldo; other methods (QRIS/VA, simulated external) pay rent + service fee outside and only the deposit
  -- is debited here. The rental_payment:<client_id> entry is what later deposit refunds are gated on.
  perform public.ensure_opening_balance(new.user_id);
  perform pg_advisory_xact_lock(hashtext(new.user_id::text));
  v_days := coalesce(new.booked_days, greatest(1, (new.return_date - new.pickup_date)));
  v_total := case
    when new.payment_method_id = 1 then v_price_per_day * v_days + 5000 + 100000
    else 100000
  end;

  select coalesce(sum(amount), 0)::integer
    into v_balance
    from public.ledger_entries
   where user_id = new.user_id;

  if v_balance < v_total then
    raise exception 'Saldo GearHub tidak cukup untuk menyewa gear ini (butuh %)', v_total;
  end if;

  insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
  values (
    new.user_id,
    new.client_id,
    'rental_payment:' || new.client_id::text,
    'RENTAL_PAYMENT',
    -v_total,
    case
      when new.payment_method_id = 1 then
        'Pembayaran sewa ' || v_gear_name || ' (' || v_days || ' hari + biaya layanan + deposit)'
      else 'Deposit sewa ' || v_gear_name || ' (ditahan dari Saldo)'
    end
  )
  on conflict (entry_key) do nothing;

  -- Issue a 6-digit pickup code for real user-owned gears (seed catalog gears with owner_id IS NULL skip PIN).
  if v_owner_id is not null then
    insert into public.rental_handoffs (rental_client_id, gear_id, pickup_code)
    values (new.client_id, new.gear_id, public.generate_pickup_code())
    on conflict (rental_client_id) do nothing;
  end if;

  return new;
end;
$$;

create or replace function public.settle_rental_ledger() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  v_owner_id uuid;
  v_gear_name text;
  v_price_per_day integer;
  v_days integer;
  v_refund integer;
  v_income integer;
  v_damage_comp integer;
  v_deposit_paid boolean;
begin
  select g.owner_id, g.name, g.price_per_day
    into v_owner_id, v_gear_name, v_price_per_day
    from public.gears g
   where g.id = new.gear_id;

  -- Only deposits actually debited from Saldo are refunded or paid out as damage compensation; rentals
  -- paid externally before 20261211000003 never moved a deposit through the ledger.
  v_deposit_paid := exists (
    select 1 from public.ledger_entries l where l.entry_key = 'rental_payment:' || new.client_id::text
  );

  -- Refund held deposit when a waiting rental is cancelled or expires unclaimed.
  if new.status = 'DIBATALKAN' and old.status is distinct from 'DIBATALKAN' then
    if not v_deposit_paid then
      return new;
    end if;
    perform public.ensure_opening_balance(new.user_id);
    insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
    values (
      new.user_id,
      new.client_id,
      'rental_cancel_refund:' || new.client_id::text,
      'DEPOSIT_REFUND',
      100000,
      'Pengembalian deposit pembatalan ' || coalesce(v_gear_name, 'gear')
    )
    on conflict (entry_key) do nothing;
    return new;
  end if;

  -- Settle two-phase escrow when owner approves or resolves a dispute.
  if new.owner_review in ('APPROVED', 'RESOLVED')
     and old.owner_review is distinct from new.owner_review then
    v_refund := least(
      100000,
      greatest(
        0,
        coalesce(
          new.deposit_refund_amount,
          public.extract_proposed_refund(new.deposit_status, new.return_notes),
          0
        )
      )
    );

    if not v_deposit_paid then
      v_refund := 0;
    end if;

    if v_refund > 0 then
      perform public.ensure_opening_balance(new.user_id);
      insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
      values (
        new.user_id,
        new.client_id,
        'deposit_refund:' || new.client_id::text,
        'DEPOSIT_REFUND',
        v_refund,
        'Pengembalian deposit ' || coalesce(v_gear_name, 'gear')
      )
      on conflict (entry_key) do nothing;
    end if;

    if v_owner_id is not null and v_price_per_day is not null then
      perform public.ensure_opening_balance(v_owner_id);
      v_days := coalesce(new.booked_days, greatest(1, (new.return_date - new.pickup_date)));
      v_income := v_price_per_day * v_days;

      if v_income > 0 then
        insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
        values (
          v_owner_id,
          new.client_id,
          'owner_payout:' || new.client_id::text,
          'OWNER_PAYOUT',
          v_income,
          'Pendapatan sewa ' || coalesce(v_gear_name, 'gear') || ' (' || v_days || ' hari)'
        )
        on conflict (entry_key) do nothing;
      end if;

      v_damage_comp := 100000 - v_refund;
      if v_deposit_paid and v_damage_comp > 0 then
        insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
        values (
          v_owner_id,
          new.client_id,
          'damage_compensation:' || new.client_id::text,
          'DAMAGE_COMPENSATION',
          v_damage_comp,
          'Kompensasi potongan deposit ' || coalesce(v_gear_name, 'gear')
        )
        on conflict (entry_key) do nothing;
      end if;
    end if;
  end if;

  return new;
end;
$$;

-- Server-owned flag so every device can tell which rentals hold a Saldo-funded deposit
-- (the client-side paidAmount column is local-only and lost on reinstall or a second device).
alter table public.rentals
  add column if not exists deposit_from_saldo boolean not null default false;

update public.rentals r
   set deposit_from_saldo = true
 where not r.deposit_from_saldo
   and exists (
     select 1 from public.ledger_entries l where l.entry_key = 'rental_payment:' || r.client_id::text
   );

-- New rows always debit the deposit (book_rental raises and rolls back the insert otherwise);
-- clients can never change the flag afterwards.
create or replace function public.lock_deposit_from_saldo() returns trigger
language plpgsql set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    -- Mirrors book_rental(): deleted or already-cancelled inserts never debit a deposit.
    new.deposit_from_saldo := not new.deleted and coalesce(new.status, 'MENUNGGU') <> 'DIBATALKAN';
  else
    new.deposit_from_saldo := old.deposit_from_saldo;
  end if;
  return new;
end;
$$;

drop trigger if exists rentals_lock_deposit_from_saldo on public.rentals;
create trigger rentals_lock_deposit_from_saldo
  before insert or update on public.rentals
  for each row execute function public.lock_deposit_from_saldo();
