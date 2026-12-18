-- Seeded gears referenced bundled Android drawables by name (e.g. 'gear_nikon_z5_1').
-- The photos now live in the public Storage bucket `gears`, so rewrite any bare name to its public URL.
-- Idempotent: rows that already hold URLs are left untouched.
update public.gears g
set images = array(
  select case
    when i ~ '^gear_[a-z0-9_]+$'
      then 'https://giimgworaowkgnvtyhsc.supabase.co/storage/v1/object/public/gears/' || i || '.webp'
    else i
  end
  from unnest(g.images) with ordinality as t(i, ord)
  order by ord
)
where exists (select 1 from unnest(g.images) i where i ~ '^gear_[a-z0-9_]+$');
