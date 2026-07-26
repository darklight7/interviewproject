-- Baseline migration.
--
-- Intentionally empty: it exists so Flyway is wired and validated from the very first commit,
-- and so every later phase adds a new versioned migration rather than retrofitting the mechanism.
-- Schema objects start in V2__tenancy.sql.

SELECT 1;
