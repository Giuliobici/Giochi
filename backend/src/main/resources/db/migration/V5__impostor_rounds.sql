ALTER TABLE lobbies ADD COLUMN round_number INTEGER NOT NULL DEFAULT 0;
ALTER TABLE lobby_players ADD COLUMN points INTEGER NOT NULL DEFAULT 0 CHECK (points >= 0);

-- Private state is never returned directly: the game projects a view for each member.
CREATE TABLE impostor_rounds (
    lobby_id UUID PRIMARY KEY REFERENCES lobbies(id) ON DELETE CASCADE,
    state JSONB NOT NULL
);

-- Older draft versions stored personal snapshots in command receipts. Keep only the receipt.
UPDATE lobby_command_receipts SET response = '{}'::jsonb WHERE response <> '{}'::jsonb;
