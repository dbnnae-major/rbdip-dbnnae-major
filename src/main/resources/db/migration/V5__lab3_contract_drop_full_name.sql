DROP TRIGGER customer_names_compatibility ON customers;
DROP FUNCTION sync_customer_names();

ALTER TABLE customers
    DROP COLUMN full_name,
    ADD CONSTRAINT customer_name_contacts UNIQUE NULLS NOT DISTINCT (first_name, last_name, address, phone);
