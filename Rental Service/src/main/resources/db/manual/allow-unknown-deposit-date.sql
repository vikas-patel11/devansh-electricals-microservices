-- Run once on existing PostgreSQL databases before importing undated historical receipts.
ALTER TABLE rental_deposit_transactions ALTER COLUMN txn_date DROP NOT NULL;
