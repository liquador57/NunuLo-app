-- Photo attribution (author, licence, source page) shown under each plant photo.
alter table public.verified_plants add column image_credit text;

-- Other scientific names for the same species (comma-separated), so Plant.id results
-- that use a newer or older name still match the library entry.
alter table public.verified_plants add column synonyms text;
update public.verified_plants set synonyms = x.syn from (values
  ('Cheilocostus speciosus', 'Costus speciosus, Hellenia speciosa'),
  ('Blechnum orientale', 'Blechnopsis orientalis'),
  ('Orthosiphon aristatus', 'Orthosiphon stamineus, Clerodendranthus spicatus'),
  ('Tinospora crispa', 'Tinospora tuberculata'),
  ('Physalis minima', 'Physalis minor')
) as x(sci, syn) where scientific_name = x.sci;
