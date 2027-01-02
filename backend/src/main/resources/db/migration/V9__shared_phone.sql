ALTER TABLE lobbies ADD COLUMN shared_phone BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE lobbies ADD COLUMN revealed_version BIGINT;
ALTER TABLE lobby_players ADD COLUMN local_seat BOOLEAN NOT NULL DEFAULT false;
