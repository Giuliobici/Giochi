-- Keep account IDs, password hashes, sessions and lobby foreign keys unchanged.
-- Former email identifiers remain valid for existing accounts; registration
-- no longer accepts email addresses and no verification state is required.
ALTER TABLE accounts RENAME COLUMN email TO username;
ALTER TABLE accounts RENAME CONSTRAINT normalized_email TO normalized_username;
ALTER TABLE accounts RENAME CONSTRAINT accounts_email_key TO accounts_username_key;
ALTER TABLE accounts DROP COLUMN verified_at;
DROP TABLE email_tokens;
