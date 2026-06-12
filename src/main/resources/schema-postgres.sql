-- Postgres-only DDL applied after Hibernate generates the tables.
--
-- The partial unique index is the HARD guarantee against double-subscribe:
-- at most one ACTIVE subscription per user can ever exist, enforced by the
-- database under true concurrency. JPA / Hibernate cannot express a filtered
-- (partial) unique index through annotations, so it is created here.
--
-- Note: @Version (optimistic lock) does NOT solve double-subscribe — concurrent
-- subscribe calls INSERT different rows rather than UPDATE one row, so there is
-- no version to conflict on. The partial unique index is what closes that gap.
CREATE UNIQUE INDEX IF NOT EXISTS ux_active_sub
    ON subscription (user_id)
    WHERE status = 'ACTIVE';
