ALTER TABLE lobbies ADD COLUMN rotation TEXT;
ALTER TABLE impostor_rounds RENAME TO game_rounds;
CREATE TABLE game_decks (
    lobby_id UUID REFERENCES lobbies(id) ON DELETE CASCADE,
    mode TEXT NOT NULL,
    used TEXT NOT NULL,
    PRIMARY KEY (lobby_id, mode)
);
