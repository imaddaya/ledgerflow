CREATE TABLE recurring_transfers (
    id UUID PRIMARY KEY,
    from_account_id UUID NOT NULL REFERENCES accounts(id),
    to_account_id UUID NOT NULL REFERENCES accounts(id),
    created_by UUID NOT NULL REFERENCES app_users(id),
    amount_minor BIGINT NOT NULL CHECK (amount_minor > 0),
    description VARCHAR(140) NOT NULL,
    interval_days INTEGER NOT NULL CHECK (interval_days BETWEEN 1 AND 365),
    next_run_at TIMESTAMP WITH TIME ZONE NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE','PAUSED','CANCELLED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_transfer_id UUID REFERENCES transfers(id),
    version BIGINT NOT NULL DEFAULT 0,
    CHECK (from_account_id <> to_account_id)
);
CREATE INDEX recurring_due_idx ON recurring_transfers(status,next_run_at);
