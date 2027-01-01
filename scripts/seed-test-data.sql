-- Sample catalogue for the local Docker test environment (docker-compose.test.yml).
-- NOT a Flyway migration: keep it out of db/migration so it never reaches production.
-- Safe to run more than once. Same data as SampleDataLoader (profile "local").
--
--   docker compose -f docker-compose.test.yml exec -T db psql -U postgres -d honey_dev < scripts/seed-test-data.sql

BEGIN;

INSERT INTO categories (name, slug, description) VALUES
    ('Forest',   'forest', 'Dark, rich honey from forest blossoms and honeydew'),
    ('Ливадски', 'meadow', 'Light, mild meadow honey')
ON CONFLICT (name) DO NOTHING;

INSERT INTO products (name, description, price, stock, category_id, active)
SELECT p.name, p.description, p.price, p.stock, c.id, TRUE
FROM (VALUES
    ('Планински мед 950г', 'Планински интензивен мед, богат со минерали', 600.00, 50, 'forest'),
    ('Ливадски Мед 950г',  'Нежен и ароматичен, со природна жолта боја', 600.00, 30, 'meadow')
) AS p(name, description, price, stock, category_slug)
JOIN categories c ON c.slug = p.category_slug
WHERE NOT EXISTS (SELECT 1 FROM products x WHERE x.name = p.name);

COMMIT;

SELECT c.name AS category, p.id, p.name, p.price, p.stock
FROM products p JOIN categories c ON c.id = p.category_id
ORDER BY p.id;
