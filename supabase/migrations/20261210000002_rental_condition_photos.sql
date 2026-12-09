-- Condition photos were uploaded to the public "conditions" bucket but never linked to a rental,
-- so the owner could not see them. Rentals now keep the photo URLs per stage.
alter table public.rentals
  add column if not exists pickup_photos text[] not null default '{}',
  add column if not exists return_photos text[] not null default '{}';

-- Photos are evidence: only add_rental_condition_photos may change them, never a direct client write.
create or replace function public.guard_condition_photos() returns trigger
language plpgsql set search_path = '' as $$
begin
  if current_setting('gearhub.condition_photos', true) = '1' then
    return new;
  end if;
  if tg_op = 'UPDATE' then
    new.pickup_photos := old.pickup_photos;
    new.return_photos := old.return_photos;
  else
    new.pickup_photos := '{}';
    new.return_photos := '{}';
  end if;
  return new;
end;
$$;

drop trigger if exists guard_condition_photos on public.rentals;
create trigger guard_condition_photos
  before insert or update on public.rentals
  for each row execute function public.guard_condition_photos();

create or replace function public.add_rental_condition_photos(p_client_id uuid, p_stage text, p_urls text[])
returns void
language plpgsql security definer set search_path = '' as $$
begin
  if p_stage not in ('PICKUP', 'RETURN') then
    raise exception 'Tahap foto tidak dikenal';
  end if;
  perform set_config('gearhub.condition_photos', '1', true);
  update public.rentals r
     set pickup_photos = case when p_stage = 'PICKUP' then r.pickup_photos || p_urls else r.pickup_photos end,
         return_photos = case when p_stage = 'RETURN' then r.return_photos || p_urls else r.return_photos end
   where r.client_id = p_client_id
     and r.user_id = auth.uid();
  if not found then
    raise exception 'Sewa belum tersinkron, foto kondisi belum bisa disimpan';
  end if;
  perform set_config('gearhub.condition_photos', '', true);
end;
$$;

revoke all on function public.add_rental_condition_photos(uuid, text, text[]) from public, anon;
grant execute on function public.add_rental_condition_photos(uuid, text, text[]) to authenticated;

-- Backfill photos uploaded before this migration (named condition_<rental id>_<index>_<millis>.jpg).
-- For a returned rental the last upload batch (within 60s of the newest file) is the return check;
-- everything earlier is the pickup check.
do $$
begin
  perform set_config('gearhub.condition_photos', '1', true);
  with files as (
    select split_part(o.name, '_', 2)::bigint as rental_id,
           o.created_at,
           'https://giimgworaowkgnvtyhsc.supabase.co/storage/v1/object/public/conditions/' || o.name as url
      from storage.objects o
     where o.bucket_id = 'conditions'
       and o.name ~ '^condition_[0-9]+_[0-9]+_[0-9]+\.jpg$'
  ),
  staged as (
    select f.rental_id, f.url, f.created_at,
           (r.status = 'SELESAI' and f.created_at > max(f.created_at) over (partition by f.rental_id) - interval '60 seconds') as is_return
      from files f
      join public.rentals r on r.id = f.rental_id
  )
  update public.rentals r
     set pickup_photos = coalesce((select array_agg(s.url order by s.created_at) from staged s where s.rental_id = r.id and not s.is_return), '{}'),
         return_photos = coalesce((select array_agg(s.url order by s.created_at) from staged s where s.rental_id = r.id and s.is_return), '{}')
   where r.id in (select rental_id from staged)
     and r.pickup_photos = '{}'
     and r.return_photos = '{}';
  perform set_config('gearhub.condition_photos', '', true);
end $$;
