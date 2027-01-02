-- Whether the games come as they were picked or at random.
ALTER TABLE lobbies ADD COLUMN random_order BOOLEAN NOT NULL DEFAULT false;
