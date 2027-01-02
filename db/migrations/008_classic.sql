ALTER TABLE lobbies ADD COLUMN custom_cards TEXT NOT NULL DEFAULT '';
CREATE TABLE lobby_rules (
    lobby_id UUID REFERENCES lobbies(id) ON DELETE CASCADE,
    started INTEGER NOT NULL,
    ends INTEGER NOT NULL,
    instruction TEXT NOT NULL,
    PRIMARY KEY (lobby_id, started)
);
