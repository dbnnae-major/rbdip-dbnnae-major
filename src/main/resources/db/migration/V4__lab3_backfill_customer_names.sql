-- Use the same trigger for historical rows and concurrent legacy writes.
UPDATE customers SET full_name = full_name WHERE first_name IS NULL;

ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL;
