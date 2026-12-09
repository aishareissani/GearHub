-- Harden two-sided rental workflow, atomic booking exclusion, two-phase deposit escrow,
-- dispute resolution, and server-side deadline automation.
-- Apply manually in the Supabase SQL Editor (do not push automatically).

create extension if not exists btree_gist;

-- 1. Link bookings to rentals (single source of truth) and enforce atomic non-overlapping dates.
alter table public.bookings
  add column if not exists rental_id bigint references public.rentals (id) on delete cascade;

create index if not exists bookings_rental_id_idx on public.bookings (rental_id);

-- Backfill rental_id for active rentals whose booking rows already exist.
update public.bookings b
   set rental_id = r.id
  from public.rentals r
 where b.rental_id is null
   and not r.deleted
   and coalesce(r.status, 'MENUNGGU') <> 'DIBATALKAN'
   and b.gear_id = r.gear_id
   and b.start_date = r.pickup_date
   and b.end_date = r.return_date;

-- Remove exact duplicate booking rows before installing the exclusion constraint.
delete from public.bookings a
 using public.bookings b
 where a.id > b.id
   and a.gear_id = b.gear_id
   and a.start_date = b.start_date
   and a.end_date = b.end_date;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'bookings_no_overlap'
  ) then
    alter table public.bookings
      add constraint bookings_no_overlap
      exclude using gist (
        gear_id with =,
        daterange(start_date, end_date, '[]') with &&
      );
  end if;
end $$;

-- 2. Two-phase escrow & dispute resolution metadata on rentals.
alter table public.rentals
  add column if not exists deposit_refund_amount integer
    check (deposit_refund_amount is null or (deposit_refund_amount >= 0 and deposit_refund_amount <= 100000)),
  add column if not exists return_submitted_at timestamptz,
  add column if not exists owner_reviewed_at timestamptz,
  add column if not exists dispute_resolved_at timestamptz,
  add column if not exists dispute_resolution_note text;

-- Expand owner_review check constraint to include RESOLVED as the dispute terminal state.
do $$
declare
  v_conname text;
begin
  for v_conname in
    select conname
      from pg_constraint
     where conrelid = 'public.rentals'::regclass
       and contype = 'c'
       and pg_get_constraintdef(oid) like '%owner_review%'
  loop
    execute format('alter table public.rentals drop constraint %I', v_conname);
  end loop;

  alter table public.rentals
    add constraint rentals_owner_review_check
    check (owner_review is null or owner_review in ('PENDING', 'APPROVED', 'DISPUTED', 'RESOLVED'));
end $$;

-- Helper to derive the proposed refund (0..100000) from deposit_status and return_notes so older and
-- newer app builds stay wire-compatible on upsert without requiring extra client-sent columns.
create or replace function public.extract_proposed_refund(p_deposit_status text, p_return_notes text)
returns integer
language plpgsql immutable set search_path = '' as $$
declare
  v_match text[];
  v_digits text;
  v_parsed integer;
begin
  if p_deposit_status = 'REFUNDED' then
    return 100000;
  elsif p_deposit_status in ('DISPUTED', 'FORFEITED') then
    return 0;
  elsif p_deposit_status = 'PARTIAL' and p_return_notes is not null then
    v_match := regexp_match(p_return_notes, 'Dikembalikan:\s*Rp\s*([0-9.,]+)');
    if v_match is not null then
      v_digits := regexp_replace(v_match[1], '[^0-9]', '', 'g');
      if length(v_digits) > 0 then
        v_parsed := least(100000, greatest(0, v_digits::integer));
        return v_parsed;
      end if;
    end if;
  end if;
  return null;
end;
$$;

-- Backfill deposit_refund_amount for already-settled rows.
update public.rentals
   set deposit_refund_amount = public.extract_proposed_refund(deposit_status, return_notes)
 where deposit_refund_amount is null
   and deposit_status is not null;

-- 3. Restrict direct DELETE so renters can never wipe active, completed, or disputed rentals.
drop policy if exists "users delete own rentals" on public.rentals;
drop policy if exists "users delete own waiting or cancelled rentals" on public.rentals;
create policy "users delete own waiting or cancelled rentals" on public.rentals
  for delete to authenticated
  using (
    user_id = auth.uid()
    and coalesce(status, 'MENUNGGU') in ('MENUNGGU', 'DIBATALKAN')
    and owner_review is null
  );

-- 4. Atomic booking trigger: enforce anti-self-rental, owner availability window, and GiST exclusion.
create or replace function public.book_rental() returns trigger
language plpgsql security definer set search_path = '' as $$
declare
  v_owner_id uuid;
  v_avail_from date;
  v_avail_until date;
begin
  if new.deleted or new.status = 'DIBATALKAN' then
    return new;
  end if;

  select g.owner_id, g.available_from, g.available_until
    into v_owner_id, v_avail_from, v_avail_until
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

  begin
    insert into public.bookings (gear_id, start_date, end_date, rental_id)
    values (new.gear_id, new.pickup_date, new.return_date, new.id);
  exception
    when exclusion_violation then
      raise exception 'Gear sudah dibooking pada tanggal tersebut';
  end;

  return new;
end;
$$;

-- Keep bookings synced when rentals are cancelled, deleted, or picked up early.
create or replace function public.release_rental_booking() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'DELETE' then
    delete from public.bookings
     where rental_id = old.id
        or (rental_id is null
            and gear_id = old.gear_id
            and start_date = old.pickup_date
            and end_date = old.return_date);
    return old;
  end if;

  if new.deleted or new.status = 'DIBATALKAN' then
    delete from public.bookings
     where rental_id = old.id
        or (rental_id is null
            and gear_id = old.gear_id
            and start_date = old.pickup_date
            and end_date = old.return_date);
    return new;
  end if;

  if new.pickup_date is distinct from old.pickup_date
     or new.return_date is distinct from old.return_date then
    begin
      update public.bookings
         set start_date = new.pickup_date,
             end_date = new.return_date
       where rental_id = new.id
          or (rental_id is null
              and gear_id = old.gear_id
              and start_date = old.pickup_date
              and end_date = old.return_date);
    exception
      when exclusion_violation then
        raise exception 'Gear sudah dibooking pada tanggal tersebut';
    end;
  end if;

  return new;
end;
$$;

-- 5. Server-authoritative state machine & column guard for rentals.
create or replace function public.guard_owner_review() returns trigger
language plpgsql set search_path = '' as $$
declare
  v_old_status text;
  v_new_status text;
begin
  -- Privileged server RPCs (owner_review_return, resolve_rental_dispute, process_rental_deadlines)
  -- mark their own transaction so server-owned transitions pass through.
  if current_setting('gearhub.owner_review', true) = '1' then
    return new;
  end if;

  if tg_op = 'UPDATE' then
    v_old_status := coalesce(old.status, 'MENUNGGU');
    v_new_status := coalesce(new.status, v_old_status);

    -- Validate monotonic rental status transitions for renters.
    if v_new_status is distinct from v_old_status then
      -- MENUNGGU -> SELESAI is allowed: an offline pickup and return reach the server as one upsert.
      if v_old_status = 'MENUNGGU' and v_new_status not in ('BERLANGSUNG', 'SELESAI', 'DIBATALKAN') then
        raise exception 'Transisi status sewa dari MENUNGGU ke % tidak diizinkan', v_new_status;
      elsif v_old_status = 'BERLANGSUNG' and v_new_status <> 'SELESAI' then
        raise exception 'Sewa yang sedang berlangsung hanya bisa ditandai selesai';
      elsif v_old_status = 'SELESAI' then
        raise exception 'Status sewa yang sudah selesai tidak bisa diubah';
      elsif v_old_status = 'DIBATALKAN' then
        raise exception 'Status sewa yang sudah dibatalkan tidak bisa diubah';
      end if;
    end if;

    -- Prevent mutating immutable booking identity columns after creation.
    new.gear_id := old.gear_id;
    new.user_id := old.user_id;
    new.payment_method_id := old.payment_method_id;
    new.return_date := old.return_date;
    if v_old_status <> 'MENUNGGU' then
      new.pickup_date := old.pickup_date;
    end if;

    -- Server-owned review and resolution columns cannot be spoofed by client PATCH/upsert.
    new.owner_review := old.owner_review;
    new.owner_reviewed_at := old.owner_reviewed_at;
    new.dispute_resolved_at := old.dispute_resolved_at;
    new.dispute_resolution_note := old.dispute_resolution_note;
    new.return_submitted_at := old.return_submitted_at;

    -- Once a return has entered review (PENDING, APPROVED, DISPUTED, or RESOLVED), lock settlement fields.
    if old.owner_review is not null then
      new.deposit_status := old.deposit_status;
      new.deposit_refund_amount := old.deposit_refund_amount;
      new.return_notes := old.return_notes;
    end if;

    -- Transitioning into SELESAI starts the two-phase escrow review window (or opens DISPUTED directly
    -- when the renter reports major damage / missing core item). Always derive refund server-side.
    if v_new_status = 'SELESAI' and v_old_status is distinct from 'SELESAI' then
      new.return_submitted_at := now();
      if new.deposit_status is not null and new.owner_review is null then
        new.owner_review := case
          when new.deposit_status = 'DISPUTED' then 'DISPUTED'
          else 'PENDING'
        end;
      end if;
      new.deposit_refund_amount := public.extract_proposed_refund(new.deposit_status, new.return_notes);
    elsif v_new_status = 'DIBATALKAN' and v_old_status is distinct from 'DIBATALKAN' then
      new.deposit_refund_amount := public.extract_proposed_refund(new.deposit_status, new.return_notes);
    elsif old.owner_review is null then
      new.deposit_refund_amount := old.deposit_refund_amount;
    end if;
  else
    -- INSERT: strip spoofed review fields; if an offline rental syncs already returned, open review.
    new.owner_reviewed_at := null;
    new.dispute_resolved_at := null;
    new.dispute_resolution_note := null;
    if new.status = 'SELESAI' and new.deposit_status is not null then
      new.owner_review := case
        when new.deposit_status = 'DISPUTED' then 'DISPUTED'
        else 'PENDING'
      end;
      new.return_submitted_at := now();
      new.deposit_refund_amount := public.extract_proposed_refund(new.deposit_status, new.return_notes);
    else
      new.owner_review := null;
      new.return_submitted_at := null;
      new.deposit_refund_amount := case
        when new.status = 'DIBATALKAN' then public.extract_proposed_refund(new.deposit_status, new.return_notes)
        else null
      end;
    end if;
  end if;

  return new;
end;
$$;

-- 6. Owner review RPC (approve or dispute a pending return).
create or replace function public.owner_review_return(p_client_id uuid, p_approve boolean, p_note text default null)
returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform set_config('gearhub.owner_review', '1', true);
  update public.rentals r
     set owner_review = case when p_approve then 'APPROVED' else 'DISPUTED' end,
         owner_reviewed_at = now(),
         deposit_status = case when p_approve then r.deposit_status else 'DISPUTED' end,
         deposit_refund_amount = case
           when p_approve then coalesce(
             r.deposit_refund_amount,
             public.extract_proposed_refund(r.deposit_status, r.return_notes),
             0
           )
           else 0
         end,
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
  perform set_config('gearhub.owner_review', '', true);
end;
$$;

-- 7. Dispute resolution RPC: provides a clean terminal state out of DISPUTED.
create or replace function public.resolve_rental_dispute(
  p_client_id uuid,
  p_refund_amount integer,
  p_note text default null
)
returns void
language plpgsql security definer set search_path = '' as $$
declare
  v_clean_note text;
  v_new_deposit_status text;
begin
  if p_refund_amount is null or p_refund_amount < 0 or p_refund_amount > 100000 then
    raise exception 'Nominal pengembalian deposit harus antara Rp0 sampai Rp100.000';
  end if;

  v_clean_note := nullif(trim(p_note), '');
  v_new_deposit_status := case
    when p_refund_amount = 100000 then 'REFUNDED'
    when p_refund_amount = 0 then 'FORFEITED'
    else 'PARTIAL'
  end;

  perform set_config('gearhub.owner_review', '1', true);
  update public.rentals r
     set owner_review = 'RESOLVED',
         deposit_status = v_new_deposit_status,
         deposit_refund_amount = p_refund_amount,
         dispute_resolved_at = now(),
         dispute_resolution_note = v_clean_note,
         return_notes = concat_ws(
           E'\n\n',
           r.return_notes,
           'Sengketa diselesaikan (pengembalian deposit Rp' || p_refund_amount || ')'
             || coalesce(': ' || v_clean_note, '.')
         ),
         updated_at = now()
   where r.client_id = p_client_id
     and r.owner_review = 'DISPUTED'
     and exists (
       select 1 from public.gears g
        where g.id = r.gear_id and g.owner_id = auth.uid()
     );
  if not found then
    raise exception 'Sengketa ini tidak bisa diselesaikan';
  end if;
  perform set_config('gearhub.owner_review', '', true);
end;
$$;

revoke all on function public.resolve_rental_dispute(uuid, integer, text) from public, anon;
grant execute on function public.resolve_rental_dispute(uuid, integer, text) to authenticated;

-- 8. Server-side delayed automatic transitions (unclaimed expiry + 48h owner review auto-approve).
create or replace function public.process_rental_deadlines()
returns integer
language plpgsql security definer set search_path = '' as $$
declare
  v_expired integer := 0;
  v_approved integer := 0;
begin
  perform set_config('gearhub.owner_review', '1', true);

  -- Cancel rentals never picked up past their return date and mark full deposit refund.
  update public.rentals r
     set status = 'DIBATALKAN',
         deposit_status = 'REFUNDED',
         deposit_refund_amount = 100000,
         return_notes = coalesce(
           r.return_notes,
           'Gear tidak diambil sampai tanggal kembali. Sewa dibatalkan otomatis dan deposit dikembalikan.'
         ),
         updated_at = now()
   where not r.deleted
     and coalesce(r.status, 'MENUNGGU') = 'MENUNGGU'
     and r.return_date < current_date;
  get diagnostics v_expired = row_count;

  -- Auto-approve pending returns if the owner does not respond within 48 hours.
  update public.rentals r
     set owner_review = 'APPROVED',
         owner_reviewed_at = now(),
         deposit_refund_amount = coalesce(
           r.deposit_refund_amount,
           public.extract_proposed_refund(r.deposit_status, r.return_notes),
           0
         ),
         return_notes = concat_ws(
           E'\n\n',
           r.return_notes,
           'Disetujui otomatis karena pemilik tidak merespons dalam 48 jam.'
         ),
         updated_at = now()
   where not r.deleted
     and r.status = 'SELESAI'
     and r.owner_review = 'PENDING'
     and coalesce(r.deposit_status, '') <> 'DISPUTED'
     and coalesce(r.return_submitted_at, r.updated_at) < now() - interval '48 hours';
  get diagnostics v_approved = row_count;

  perform set_config('gearhub.owner_review', '', true);
  return v_expired + v_approved;
end;
$$;

revoke all on function public.process_rental_deadlines() from public, anon, authenticated;

-- Schedule hourly if pg_cron is enabled on this Supabase project.
do $$
begin
  if exists (select 1 from pg_extension where extname = 'pg_cron') then
    if not exists (select 1 from cron.job where jobname = 'gearhub_rental_deadlines') then
      perform cron.schedule(
        'gearhub_rental_deadlines',
        '0 * * * *',
        'select public.process_rental_deadlines();'
      );
    end if;
  end if;
end $$;
