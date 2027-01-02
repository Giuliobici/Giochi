CREATE TABLE sessions (
    token_hash TEXT PRIMARY KEY,
    csrf TEXT NOT NULL,
    account_id UUID REFERENCES accounts(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX session_account ON sessions(account_id);
CREATE INDEX session_expiry ON sessions(expires_at);

-- A registration becomes an account only when the owner opens that exact link.
CREATE TABLE email_tokens (
    token_hash TEXT PRIMARY KEY,
    purpose TEXT NOT NULL CHECK (purpose IN ('verify', 'reset')),
    email TEXT NOT NULL,
    pending_hash TEXT,
    account_id UUID REFERENCES accounts(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    CHECK (
        (purpose = 'verify' AND pending_hash IS NOT NULL AND account_id IS NULL) OR
        (purpose = 'reset' AND pending_hash IS NULL AND account_id IS NOT NULL)
    )
);
CREATE INDEX token_email ON email_tokens(email);
CREATE INDEX token_expiry ON email_tokens(expires_at);

CREATE TABLE auth_limits (
    bucket TEXT PRIMARY KEY,
    attempts INTEGER NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX limit_expiry ON auth_limits(expires_at);
