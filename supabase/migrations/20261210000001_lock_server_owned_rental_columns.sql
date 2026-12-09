-- owner_review and renter_name are server-owned. The renter's update/insert policies cover every
-- column, so without this guard a renter could approve their own return or spoof their name.

create or replace function public.guard_owner_review() returns trigger
language plpgsql set search_path = '' as $$
begin
  -- owner_review_return marks its own transaction so the owner's decision passes through.
  if current_setting('gearhub.owner_review', true) = '1' then
    return new;
  end if;

  if tg_op = 'UPDATE' then
    new.owner_review := old.owner_review;
    -- A reviewed return is final: a late renter upsert must not overwrite the owner's decision.
    if old.owner_review in ('APPROVED', 'DISPUTED') then
      new.deposit_status := old.deposit_status;
      new.return_notes := old.return_notes;
    end if;
    -- Only the transition into SELESAI asks for review, so returns from before this feature stay unreviewed.
    if new.status = 'SELESAI' and old.status is distinct from 'SELESAI'
       and new.deposit_status is not null and new.owner_review is null then
      new.owner_review := 'PENDING';
    end if;
  else
    new.owner_review := case
      when new.status = 'SELESAI' and new.deposit_status is not null then 'PENDING'
    end;
  end if;
  return new;
end;
$$;

create or replace function public.owner_review_return(p_client_id uuid, p_approve boolean, p_note text default null)
returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform set_config('gearhub.owner_review', '1', true);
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
  perform set_config('gearhub.owner_review', '', true);
end;
$$;

-- Recompute renter_name on every write so a direct PATCH cannot spoof it.
drop trigger if exists set_rental_renter_name on public.rentals;
create trigger set_rental_renter_name
  before insert or update on public.rentals
  for each row execute function public.set_rental_renter_name();
