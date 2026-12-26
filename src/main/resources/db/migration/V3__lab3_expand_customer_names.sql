ALTER TABLE customers
    ADD COLUMN first_name VARCHAR(255),
    ADD COLUMN last_name VARCHAR(255);

-- Keep both application versions writable until old instances have drained.
CREATE FUNCTION sync_customer_names() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    separator integer;
BEGIN
    IF NEW.full_name IS NOT NULL AND
       (NEW.first_name IS NULL OR NEW.full_name IS DISTINCT FROM OLD.full_name) THEN
        separator := strpos(NEW.full_name, ' ');
        IF separator > 0 AND separator < length(NEW.full_name) THEN
            NEW.first_name := left(NEW.full_name, separator - 1);
            NEW.last_name := substr(NEW.full_name, separator + 1);
        ELSE
            NEW.first_name := NEW.full_name;
            NEW.last_name := '';
        END IF;
    ELSE
        NEW.full_name := NEW.first_name ||
            CASE WHEN NEW.last_name = '' THEN '' ELSE ' ' || NEW.last_name END;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER customer_names_compatibility
BEFORE INSERT OR UPDATE OF full_name, first_name, last_name ON customers
FOR EACH ROW EXECUTE FUNCTION sync_customer_names();
