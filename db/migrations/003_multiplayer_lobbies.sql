CREATE TABLE lobbies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(8) NOT NULL UNIQUE,
    host_player_id UUID,
    status VARCHAR(16) NOT NULL DEFAULT 'waiting' CHECK (status IN ('waiting', 'playing', 'finished')),
    mode VARCHAR(24) NOT NULL DEFAULT 'impostore',
    intensity VARCHAR(16) NOT NULL DEFAULT 'medium' CHECK (intensity IN ('soft', 'medium', 'intense')),
    version BIGINT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT now() + interval '12 hours'
);

CREATE TABLE lobby_players (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lobby_id UUID NOT NULL REFERENCES lobbies(id) ON DELETE CASCADE,
    account_id UUID REFERENCES accounts(id) ON DELETE CASCADE,
    guest_token_hash VARCHAR(64) UNIQUE,
    csrf_token VARCHAR(64),
    display_name VARCHAR(24) NOT NULL,
    is_ready BOOLEAN NOT NULL DEFAULT false,
    alcohol_enabled BOOLEAN NOT NULL DEFAULT false,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT lobby_player_identity CHECK (
        (account_id IS NOT NULL AND guest_token_hash IS NULL AND csrf_token IS NULL)
        OR (account_id IS NULL AND guest_token_hash IS NOT NULL AND csrf_token IS NOT NULL)
    )
);

ALTER TABLE lobbies
    ADD CONSTRAINT lobbies_host_player_fk
    FOREIGN KEY (host_player_id) REFERENCES lobby_players(id) ON DELETE SET NULL DEFERRABLE INITIALLY DEFERRED;

CREATE UNIQUE INDEX lobby_players_account_unique
    ON lobby_players(lobby_id, account_id) WHERE account_id IS NOT NULL;
CREATE INDEX lobby_players_lobby_joined_idx ON lobby_players(lobby_id, joined_at);
CREATE INDEX lobbies_expiry_idx ON lobbies(expires_at);
