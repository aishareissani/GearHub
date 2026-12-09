-- Backfill the server wallet ledger from existing rental history so users who transacted before
-- 20261211000001 keep their Saldo GearHub instead of resetting to the Rp250.000 opening balance.
-- Mirrors book_rental() / settle_rental_ledger() and uses the same entry_key values, so it is
-- idempotent and never double-posts against entries those triggers already wrote.
-- Apply manually in the Supabase SQL Editor AFTER 20261211000001_wallet_ledger_and_pickup_pin.sql.

-- 1. Opening balance for every renter and gear owner that appears in rental history.
insert into public.ledger_entries (user_id, entry_key, entry_type, amount, note)
select u.user_id, 'opening_balance:' || u.user_id::text, 'OPENING_BALANCE', 250000, 'Saldo awal GearHub'
  from (
    select r.user_id from public.rentals r where r.user_id is not null
    union
    select g.owner_id from public.rentals r join public.gears g on g.id = r.gear_id where g.owner_id is not null
  ) u
 where exists (select 1 from auth.users au where au.id = u.user_id)
on conflict (entry_key) do nothing;

-- 2. Saldo payments (payment_method_id = 1): rental days + service fee + deposit.
insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
select r.user_id,
       r.client_id,
       'rental_payment:' || r.client_id::text,
       'RENTAL_PAYMENT',
       -(g.price_per_day * coalesce(r.booked_days, greatest(1, r.return_date - r.pickup_date)) + 5000 + 100000),
       'Pembayaran sewa ' || g.name || ' (riwayat)'
  from public.rentals r
  join public.gears g on g.id = r.gear_id
 where not r.deleted
   and r.payment_method_id = 1
   and exists (select 1 from auth.users au where au.id = r.user_id)
on conflict (entry_key) do nothing;

-- 3. Deposit refunds for cancelled rentals.
insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
select r.user_id,
       r.client_id,
       'rental_cancel_refund:' || r.client_id::text,
       'DEPOSIT_REFUND',
       100000,
       'Pengembalian deposit pembatalan ' || coalesce(g.name, 'gear') || ' (riwayat)'
  from public.rentals r
  left join public.gears g on g.id = r.gear_id
 where not r.deleted
   and r.status = 'DIBATALKAN'
   and exists (select 1 from auth.users au where au.id = r.user_id)
on conflict (entry_key) do nothing;

-- 4. Settled returns: SELESAI and not awaiting owner review (APPROVED, RESOLVED, or legacy pre-escrow NULL).
with settled as (
  select r.client_id,
         r.user_id,
         g.owner_id,
         g.name as gear_name,
         g.price_per_day * coalesce(r.booked_days, greatest(1, r.return_date - r.pickup_date)) as income,
         least(100000, greatest(0, coalesce(
           r.deposit_refund_amount,
           public.extract_proposed_refund(r.deposit_status, r.return_notes),
           0
         ))) as refund
    from public.rentals r
    join public.gears g on g.id = r.gear_id
   where not r.deleted
     and r.status = 'SELESAI'
     and (r.owner_review is null or r.owner_review in ('APPROVED', 'RESOLVED'))
     and exists (select 1 from auth.users au where au.id = r.user_id)
)
insert into public.ledger_entries (user_id, rental_client_id, entry_key, entry_type, amount, note)
select user_id, client_id, 'deposit_refund:' || client_id::text, 'DEPOSIT_REFUND', refund,
       'Pengembalian deposit ' || gear_name || ' (riwayat)'
  from settled where refund > 0
union all
select owner_id, client_id, 'owner_payout:' || client_id::text, 'OWNER_PAYOUT', income,
       'Pendapatan sewa ' || gear_name || ' (riwayat)'
  from settled where owner_id is not null and income > 0
union all
select owner_id, client_id, 'damage_compensation:' || client_id::text, 'DAMAGE_COMPENSATION', 100000 - refund,
       'Kompensasi potongan deposit ' || gear_name || ' (riwayat)'
  from settled where owner_id is not null and refund < 100000
on conflict (entry_key) do nothing;
