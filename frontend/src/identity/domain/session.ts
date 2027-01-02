/** GET /api/v1/session: a guest has one too, with no username */
export interface Session {
  username: string;
  /** sent back with every command (X-CSRF-Token) */
  csrf: string;
}
