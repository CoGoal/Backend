--liquibase formatted sql
--changeset cogoal:005-deposit-events
ALTER TABLE deposits ADD COLUMN published BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX deposits_outgoing ON deposits(published, status, id);
CREATE INDEX pacts_due ON pacts(next_check_at);
