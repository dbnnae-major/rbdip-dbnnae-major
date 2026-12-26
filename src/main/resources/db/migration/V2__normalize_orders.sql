CREATE TABLE customers (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    address VARCHAR(500),
    phone VARCHAR(50),
    CONSTRAINT customer_contacts UNIQUE NULLS NOT DISTINCT (full_name, address, phone)
);

INSERT INTO customers (full_name, address, phone)
SELECT DISTINCT customer_full_name, customer_address, customer_phone FROM orders;

ALTER TABLE orders ADD COLUMN customer_id BIGINT REFERENCES customers(id);
UPDATE orders o SET customer_id = c.id
FROM customers c
WHERE c.full_name = o.customer_full_name
  AND c.address IS NOT DISTINCT FROM o.customer_address
  AND c.phone IS NOT DISTINCT FROM o.customer_phone;

ALTER TABLE orders
    ALTER COLUMN customer_id SET NOT NULL,
    DROP COLUMN customer_full_name,
    DROP COLUMN customer_address,
    DROP COLUMN customer_phone;

-- V1 has no product ID. Reuse an unambiguous exact match, otherwise
-- create one historical product for each distinct name and price.
CREATE TEMP TABLE legacy_products ON COMMIT DROP AS
SELECT i.product_name, i.product_price,
       CASE WHEN count(p.id) = 1 THEN min(p.id) END AS product_id
FROM (SELECT DISTINCT product_name, product_price FROM order_items) i
LEFT JOIN products p ON p.name = i.product_name AND p.price = i.product_price
GROUP BY i.product_name, i.product_price;

-- Imported V1 rows may have explicit IDs beyond the sequence.
SELECT setval('products_id_seq', greatest(max(id), nextval('products_id_seq')))
FROM products;

WITH created AS (
    INSERT INTO products (name, price)
    SELECT product_name, product_price FROM legacy_products WHERE product_id IS NULL
    RETURNING id, name, price
)
UPDATE legacy_products SET product_id = created.id
FROM created
WHERE product_id IS NULL AND product_name = created.name AND product_price = created.price;

ALTER TABLE order_items ADD COLUMN product_id BIGINT REFERENCES products(id);
UPDATE order_items i SET product_id = p.product_id
FROM legacy_products p
WHERE i.product_name = p.product_name AND i.product_price = p.product_price;

ALTER TABLE order_items
    ALTER COLUMN product_id SET NOT NULL,
    DROP COLUMN product_name,
    DROP COLUMN product_price;

CREATE INDEX order_items_order_idx ON order_items (order_id);
CREATE INDEX order_items_product_idx ON order_items (product_id);
CREATE INDEX orders_customer_idx ON orders (customer_id);
