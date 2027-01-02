-- The face somebody has put at the table. It goes with the player, and the
-- player with the lobby: nothing of it is kept after. A new photo is a new id,
-- so the address of one can be cached.
CREATE TABLE player_photos (
    player_id UUID PRIMARY KEY REFERENCES lobby_players(id) ON DELETE CASCADE,
    id UUID NOT NULL UNIQUE,
    image BYTEA NOT NULL CHECK (octet_length(image) <= 40000)
);
