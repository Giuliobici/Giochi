CREATE TABLE lobby_command_receipts (
    lobby_id UUID NOT NULL REFERENCES lobbies(id) ON DELETE CASCADE,
    player_id UUID NOT NULL REFERENCES lobby_players(id) ON DELETE CASCADE,
    command_id UUID NOT NULL,
    response JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (lobby_id, player_id, command_id)
);

CREATE INDEX lobby_command_receipts_created_idx
    ON lobby_command_receipts(created_at);

CREATE INDEX lobby_players_last_seen_idx
    ON lobby_players(last_seen_at);
