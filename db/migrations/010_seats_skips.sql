-- Where each one sits round the table, as the host has arranged it. Null until
-- then, and for whoever comes in later: they sit last, in order of arrival.
ALTER TABLE lobby_players ADD COLUMN seat INTEGER;

-- Who wants to drop the round being played: player ids, comma separated.
ALTER TABLE lobbies ADD COLUMN skip_votes TEXT NOT NULL DEFAULT '';
