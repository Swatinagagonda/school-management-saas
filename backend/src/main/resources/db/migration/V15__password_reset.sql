-- =============================================================================
-- V15: self-service password reset
-- -----------------------------------------------------------------------------
--   password_reset_tokens   one-time, short-lived links sent by email
--
-- Like refresh_tokens, not tenant-scoped and without RLS: a reset link is
-- redeemed before anyone is signed in, so there is no school in context to
-- scope by. The token is looked up only by its hash, which is unguessable.
--
-- Only the SHA-256 of the token is stored. A copy of this table is useless to
-- whoever holds it: the link the user received cannot be rebuilt from it.
-- =============================================================================

CREATE TABLE password_reset_tokens (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL,
    -- Set when redeemed, or when a newer link or a password change makes it
    -- obsolete. A token is usable only while this is NULL.
    used_at     TIMESTAMPTZ,
    ip_address  VARCHAR(45),
    created_at  TIMESTAMPTZ  NOT NULL,

    CONSTRAINT uq_password_reset_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
);

-- Throttling counts a user's recent requests; clean-up sweeps by expiry.
CREATE INDEX idx_password_reset_tokens_user_created ON password_reset_tokens (user_id, created_at);
CREATE INDEX idx_password_reset_tokens_expires      ON password_reset_tokens (expires_at);
