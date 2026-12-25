ALTER TABLE recurring_transfers ADD COLUMN idempotency_key VARCHAR(80);
ALTER TABLE recurring_transfers ADD COLUMN first_run_at TIMESTAMP WITH TIME ZONE;
UPDATE recurring_transfers SET idempotency_key=CAST(id AS VARCHAR(80)), first_run_at=next_run_at;
ALTER TABLE recurring_transfers ALTER COLUMN idempotency_key SET NOT NULL;
ALTER TABLE recurring_transfers ALTER COLUMN first_run_at SET NOT NULL;
ALTER TABLE recurring_transfers ADD CONSTRAINT unique_recurring_actor_request UNIQUE (created_by,idempotency_key);
