# Chi beve? — web

A party game for 3–10 friends in a room, each on their own phone (or one
phone passed round): a lobby with a code, eleven games played in a rotation,
points to whoever loses a round. The rules and every secret (who is the
impostor, the word, the true answer) live on the server; each phone is shown
only what its player may see.
User-facing text is Italian; code and comments are English.

It has the shape of chess (`../chess`, same author), which has gaszilla's
(`../ConsumiAuto/web`): contexts split by layer, the guards, the CI, the
versioning. When in doubt about HOW something is done here, chess is where it
was worked out.

**This file is an index, not a manual.** It holds what is true in every
session; the detail lives in the code, which is commented where the *why* is
not obvious. Read the files your task touches, not all of them.

## The shape of the code

```
backend/         the server: Kotlin + Ktor (Netty), one fat jar
  src/main/kotlin/chibeve/
    app/         main(), ChibeveServer (the startup order), the application
                 assembled (the order = the security), Housekeeping
    shared/domain/  the kernel: DomainError, Clock
    platform/    technology with no domain: config (Env, PublicOrigin), db
                 (DatabaseConfig = DATABASE_URL/DB_*, Database, Migrations,
                 Sql), logging, security (Tokens), time, version, web (JSON,
                 refusals, bounded bodies, /health)
    identity/    accounts and sessions, by layer:
      domain/{model,error,port}   application/ (one use case per file)
      infrastructure/{persistence,security} + IdentityModule (composition root)
      web/       routes, SessionCookie, FieldHint, dto/, guard/ (pages, API)
    lobby/       the room: Lobby (the aggregate), its commands and changes,
                 rules/SharedPhone; application/ (Create, Join, Read,
                 RunCommand, Snapshots); web/ routes, CommandParser, dto/
                 (protocol v1), socket/ (LobbySignals, LobbyEvents)
    game/        the rounds: model/ (Round, Party, ImpostorRound, Panel,
                 RoundView, Mode…), modes/ (one file per game), rules/
                 (modules, dice, valid); infrastructure/ DeckFile (the decks
                 in resources/decks) and the JSONB of a round
  src/test/kotlin/     unit tests, no infrastructure — `./gradlew test`
  src/apiTest/kotlin/  the real server over HTTP and the socket, against a
                 throwaway Postgres (Testcontainers) — `./gradlew apiTest`
frontend/        React + TypeScript, built by Vite into frontend/dist/
  *.html         one file per page (multi-page build, NO client router): index,
                 stanza, login, account, aspetto; what every <head> shares is
                 html/head.html. A new page also goes in vite.config.ts PAGES
  src/styles.css the one global stylesheet: it imports the others, in order
    shared/      infrastructure/api.ts (call, ApiError), ui/Dialog, styles/
                 (tokens.css names the colours, buttons, fields)
    app/         the shell of every page: mount.tsx, ui/Nav, the Novità
                 (domain/changelog.ts), the version
    identity/    login and account;  catalogue/  the home, modes.json (names
                 and rules of the games), ModeIcon, Glasses (the sips)
    lobby/       domain/ (the snapshot: types and decoder; seating = the
                 geometry of the table), infrastructure/useRoom (socket,
                 polling when it is down, command queue), ui/HostSetup (one
                 question per screen; domain/setup holds the answers),
                 ui/RoundTable (before and during a hand), pages/stanza
    game/        the hand being played: PanelHand (ten games), ImpostorHand
    appearance/  theme (data-theme) and look (data-style); Festa is the base
db/migrations/   NNN_description.sql, applied in filename order at startup
e2e/             browser-side scripts against a running stack (the CI's docker job)
```

A domain and its use cases contain **no** JDBC, Ktor or serialization code,
and `platform/` knows no bounded context. It is not a convention: it is
`ArchitectureTest`, which also allows one top-level class per file, named
after it. A new context copies the shape of `identity/` and `lobby/`.

## Daily commands

```bash
docker compose up --build         # everything, on http://localhost:8080 (.env: see README)
docker compose logs -f app

cd backend && ./gradlew test      # unit tests, no infra (JDK 21)
cd backend && ./gradlew apiTest   # API tests: needs Docker (not the pages: it writes stand-ins)
cd frontend && npm test           # vitest
cd frontend && npm run build      # the pages, into frontend/dist
cd frontend && npm run dev        # Vite, /api proxied to the server
PORT=8080 node e2e/lobby.mjs      # against a running stack, never a real one
```

The jar runs from the repository root: it looks for `frontend/dist` and
`db/migrations` there (`STATIC_DIR`, `MIGRATIONS_DIR` to say otherwise), and
needs `PUBLIC_ORIGIN` (or Render's `RENDER_EXTERNAL_URL`) and a database.

**Docker on this machine** may have run out of networks ("all predefined
address pools have been fully subnetted"): ask before pruning anything;
meanwhile run Postgres and the app with `docker run` on the default bridge.

## The server

- **The protocol is v1 and the pages depend on it to the field**: endpoints,
  cookies, status codes, Italian messages, absent-not-null fields
  (`WebJson.explicitNulls = false`). The DTOs in `<context>/web/dto/` mirror
  the frontend's types; the e2e scripts check the wire.
- **A context brings its error codes**: a `<Context>ErrorStatuses` table next
  to its web layer, installed in `app/ChibeveApplication.kt` — a missing code
  reaches the browser as a 500. Lobby refusals are `{"error": "<sentence>"}`;
  account refusals are `{}` (or `{field, error}` for a 400): they never say
  whether a username exists.
- Plain JDBC on Hikari (5 connections, 30 s for the first login so a sleeping
  Neon can wake, 2 s after), SQL written out in the repositories — no ORM.
  JDBC blocks: routes call the use cases on a few IO threads per context.
- Passwords are scrypt in chess's format (`scrypt$N$r$p$salt$hash`). The
  Argon2 hashes Spring wrote until 0.26 still verify (`Argon2Verifier`) and
  are rewritten in scrypt at the next correct login.
- `schema_migrations` is keyed by file name. A database Flyway migrated
  (`flyway_schema_history`, until 0.26) is adopted on the first start.
- Kotlin nests block comments: `/api/v1/*` inside a KDoc opens one.

## Rules that outrank your instincts

Each of these is the kind of thing that gets "fixed" by mistake.

1. **Secrets never leave the server.** The impostor, the word, the true
   answer, the DJ's title, another player's vote: a round is stored whole
   (JSONB, `game/infrastructure/persistence/RoundJson.kt`) and only
   `Round.view(player)` crosses the API. A DTO is built from a view, never
   from a round or a lobby row.
2. **Every player gets their own snapshot.** A socket frame and a response
   are the lobby as THAT player sees it; `csrfToken` is only on the reader's
   own row. Never broadcast one snapshot to a room.
3. **A lobby is serialized by its Postgres row lock.** Every use case starts
   with `lobbies.lock(code)` inside one transaction that covers the lobby, the
   identities and the round (`LobbyUnitOfWork`). Two commands on one lobby
   queue up; nothing about a lobby is decided outside that lock.
4. **A command counts once.** `Idempotency-Key` (a UUID) is receipted with the
   change; the same key again is answered with the lobby as it is now and
   NOT applied. A retry after a dropped connection never plays twice.
5. **A refusal still commits what came before it.** `Snapshots.inLobby` and
   `Attempts.inTransaction` catch a DomainError, commit, and throw it after:
   the repairs of a lobby stay done, and a wrong password stays COUNTED — with
   a plain rollback the attempt limits would count nothing.
6. **Time is read, not scheduled.** A round has a deadline; `repair` applies
   it (`Round.tick`) whenever anybody reads or acts, and the socket wakes up
   at the deadline to read. A restart loses nothing: there are no in-memory
   timers to rebuild.
7. **The socket only talks, never listens.** Commands are HTTP, through the
   Origin, CSRF and membership checks; a frame from a client closes the socket.
   `LobbySignals` carry no data, only "read again". One instance of the
   server is assumed (the signals live in memory; README, "Più istanze").
8. **The body never decides who is asking.** The player comes from the cookie
   (an account's session, or the guest's `__Host-chibeve-guest-<code>`), the
   lobby from the path; a body carries only the command's own fields.
9. **Authorization is the server's, for the API and the HTML alike.** `/api`
   is default-deny (`ApiPermissions`; the lobby and account routes guard
   themselves), pages are guarded before static serving (`PagePermissions`),
   and `/` is the same page as `/index.html`. Hiding a link protects nothing.
10. **Who sits where is part of the game.** Players come in seat order
    (`lobby_players.seat`, arranged by the host) and a round keeps that order
    from a random first: the bomb goes to one's neighbour. So the FIRST player
    is public, and a role dealt to `players.first()` must not be shown by the
    order of a list (`Liar` sorts its options for this), nor by `PartyMode.turn`.
11. **Dropping a round takes a majority** of who is online
    (`Lobby.skipsNeeded`); on a shared phone one tap is enough. Nobody pays.
12. **Impostore and Chi sta mentendo? are spoken.** No text field there: the
    phones deal the card, count who is done, and take the vote.
13. **On one phone the setup stays on the phone.** Adding a name makes no
    request: `begin` carries names, games and start together, and `next` goes
    straight to the following hand. The host's row is one of the names: it
    cannot be deleted, so it takes over another's (`LobbyChange.TakeOver`).
14. **Before a hand nothing scrolls**, down to 390×664: one question per
    screen, the button always in sight.
15. **Ask for a permission, never for a kind of user.** `Permission.ACCOUNT`,
    not "is this a guest": the day a role appears, `Permission` changes and no
    route does.
16. **Deck cards are addressed by their line.** `game_decks.used` remembers
    indexes into `resources/decks/<mode>.txt`: new cards go at the END of a
    file, and a card is never reordered or removed in place.
17. **A round in progress must survive a deploy.** The JSONB keys of a round
    are a stored format: add a key with a default, never rename one.
18. **The database address comes from `DatabaseConfig`, and from nowhere
    else.** `DATABASE_URL` first (an invalid one stops the start: never a
    silent fall back), the discrete `DB_*` after; no credential in a log line.
19. **A photo is a face: as few copies as possible.** Cut and re-drawn on the
    phone (so no EXIF), one row in `player_photos` that dies with the player,
    readable by the same table only, never in a log or a snapshot (which
    carries its address). On one phone it never reaches the server.
20. **A test that has not been seen failing is not a test.** When a rule
    above gets a test, break the code on purpose and watch it go red.

## The pages

- Colours only from the tokens of `shared/styles/tokens.css`: a look
  (`appearance/styles/looks/`) changes those, and a literal colour in a
  component breaks eight looks at once. Icons are lucide's.
- The snapshot is the only state: a component draws it, a command replaces it.
  `decodeSnapshot` refuses what it does not know, so a new field of the
  protocol goes there and in the DTO together.
- A card that can be read over a shoulder stays covered until it is pressed.

## Conventions

- Backend: Kotlin (JVM 21), Ktor, kotlinx.serialization, JDBC on Hikari,
  BouncyCastle (scrypt, and Argon2 for the old hashes). Nothing else without a
  reason written next to it.
- Comments only where the *why* isn't obvious. Match the voice already in the
  files.
- User-facing text stays **Italian**; code and comments stay **English**.
  Domain errors carry the sentence the page shows — a route must never
  rephrase a rule the domain owns.
- **Every merge into `main` raises the version.** One number for the whole
  app, `VERSION` at the root: run `scripts/bump-version.sh` on every branch
  before the pull request (`major` for a new major) and commit the file. The
  CI's `Version` check refuses a pull request whose VERSION is not above
  main's. It reaches the jar as a resource (`AppVersion`, `GET /api/version`).
  The `v0.N.0` tags of the PRs up to 0.26 stay in the history.
- **Schema changes**: add a new `db/migrations/NNN_description.sql`, never edit
  an applied one (001–009 are Flyway's V1–V9, byte for byte). Migrations run
  against a database that has data in it: forward only, add nullable,
  backfill, THEN `set not null`.
- Repo `GiulioBici/Giochi`, pushed through the `personal_host` SSH alias.
  **Ask before committing.**
- **`main` is reached through a pull request, never by pushing to it.**
  `.githooks/pre-push` catches the slip locally, and needs
  `git config core.hooksPath .githooks` once per clone; the ruleset on GitHub
  is the half that counts.
