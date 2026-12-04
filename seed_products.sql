-- Run against the PostgreSQL database after the Clothes application has created its tables.
-- Adds demo products and matching stock movements. Existing products are left untouched.

BEGIN;

SET LOCAL client_encoding = 'UTF8';
SET LOCAL TIME ZONE 'Europe/Moscow';

-- Use the same lock as the application when it takes a warehouse snapshot.
SELECT pg_advisory_xact_lock(18942727039763796);

CREATE TEMP TABLE demo_product_seed (
    title text PRIMARY KEY,
    category_name text NOT NULL,
    supplier_name text NOT NULL,
    contact_info text NOT NULL,
    price numeric(19,2) NOT NULL,
    minimum int NOT NULL,
    opening int NOT NULL,
    received int NOT NULL,
    issued int NOT NULL
) ON COMMIT DROP;

INSERT INTO demo_product_seed VALUES
    ('[Демо] Кабель USB-C 1 м',       'Кабели',              'Демо Техснаб',  'tech@example.com',   350.00, 10, 40, 20, 35),
    ('[Демо] Адаптер USB-C 65 Вт',    'Зарядные устройства', 'Демо Техснаб',  'tech@example.com',  2100.50,  5, 12,  4, 13),
    ('[Демо] SSD 1 ТБ',              'Накопители',          'Демо Комплект', 'sales@example.com', 4950.00,  4, 18,  5, 12),
    ('[Демо] Клавиатура проводная',   'Периферия',           'Демо Комплект', 'sales@example.com',  950.00,  3, 10,  0, 10),
    ('[Демо] Мышь беспроводная',      'Периферия',           'Демо Комплект', 'sales@example.com',  790.00,  5, 24, 10, 18),
    ('[Демо] Веб-камера 1080p',      'Периферия',           'Демо Комплект', 'sales@example.com', 1950.00,  4,  8,  3,  9),
    ('[Демо] Наушники Bluetooth',    'Аудио',                'Демо Техснаб',  'tech@example.com',  2400.00,  3, 10,  0,  0),
    ('[Демо] Коммутатор 8 портов',    'Сетевое оборудование','Демо Сети',     'net@example.com',   1850.00,  2,  5,  0,  0),
    ('[Демо] Роутер Wi-Fi 6',         'Сетевое оборудование','Демо Сети',     'net@example.com',   4200.00,  3,  7,  2,  0),
    ('[Демо] Пауэрбанк 10000 мА·ч',   'Зарядные устройства', 'Демо Техснаб',  'tech@example.com',  1250.00,  5, 13,  8, 16),
    ('[Демо] Кабель HDMI 2 м',        'Кабели',              'Демо Техснаб',  'tech@example.com',   480.00,  2,  6,  0,  6),
    ('[Демо] Монитор 24 дюйма',       'Мониторы',            'Демо Комплект', 'sales@example.com', 8250.00,  2,  4,  2,  3);

INSERT INTO categories (name)
SELECT DISTINCT seed.category_name
FROM demo_product_seed seed
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE name = seed.category_name);

INSERT INTO suppliers (name, contact_info)
SELECT DISTINCT seed.supplier_name, seed.contact_info
FROM demo_product_seed seed
WHERE NOT EXISTS (SELECT 1 FROM suppliers WHERE name = seed.supplier_name);

-- An opening receipt precedes the reporting week. Further activity falls in the previous calendar week.
CREATE TEMP TABLE demo_seed_dates ON COMMIT DROP AS
SELECT (CURRENT_DATE - 60) + TIME '10:00' AS opening_at,
       date_trunc('week', LOCALTIMESTAMP) - INTERVAL '6 days' + INTERVAL '11 hours' AS receipt_at,
       date_trunc('week', LOCALTIMESTAMP) - INTERVAL '4 days' + INTERVAL '12 hours' AS issue_at;

CREATE TEMP TABLE demo_added_products (id bigint PRIMARY KEY, title text NOT NULL) ON COMMIT DROP;

WITH inserted AS (
    INSERT INTO products (title, category_id, supplier_id, price, stock_quantity,
                          min_stock_quantity, last_restocked_at, created_at)
    SELECT seed.title,
           (SELECT min(id) FROM categories WHERE name = seed.category_name),
           (SELECT min(id) FROM suppliers WHERE name = seed.supplier_name),
           seed.price, seed.opening + seed.received - seed.issued, seed.minimum,
           CASE WHEN seed.received > 0 THEN dates.receipt_at::date ELSE dates.opening_at::date END,
           dates.opening_at - INTERVAL '1 hour'
    FROM demo_product_seed seed
    CROSS JOIN demo_seed_dates dates
    WHERE NOT EXISTS (SELECT 1 FROM products WHERE title = seed.title)
    RETURNING id, title
)
INSERT INTO demo_added_products SELECT id, title FROM inserted;

-- NULL employee identifies these as synthetic movements, not work attributed to a real user.
WITH movement_rows AS (
    SELECT product.id AS product_id, line.type, line.occurred_at, line.quantity
    FROM demo_added_products product
    JOIN demo_product_seed seed ON seed.title = product.title
    CROSS JOIN demo_seed_dates dates
    CROSS JOIN LATERAL (VALUES
        ('RECEIPT', dates.opening_at, seed.opening),
        ('RECEIPT', dates.receipt_at, seed.received),
        ('ISSUE',   dates.issue_at,   seed.issued)
    ) AS line(type, occurred_at, quantity)
    WHERE line.quantity > 0
), movements AS (
    INSERT INTO stock_movements (type, occurred_at)
    SELECT DISTINCT type, occurred_at FROM movement_rows
    RETURNING id, type, occurred_at
)
INSERT INTO stock_movement_items (movement_id, product_id, quantity)
SELECT movements.id, movement_rows.product_id, movement_rows.quantity
FROM movement_rows
JOIN movements USING (type, occurred_at);

SELECT count(*) AS inserted_products FROM demo_added_products;

COMMIT;
