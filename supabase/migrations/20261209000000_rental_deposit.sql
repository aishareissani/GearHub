-- Deposit settlement recorded at return (cek kondisi pengembalian).
-- deposit_status: REFUNDED | PARTIAL | DISPUTED (FORFEITED from older builds); null while the deposit is held.
alter table public.rentals add column if not exists deposit_status text;
alter table public.rentals add column if not exists return_notes text;
