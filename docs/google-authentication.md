# Google sign-in: local setup

EcoSpeak registers an account automatically after valid Google OpenID Connect
sign-in. Existing generation, history, audio, quota and idempotency remain public
and shared. Signing in does not give a separate allowance or private history.
Implementation verification and owner acceptance are separate; use the
[manual UAT record](google-authentication-uat.md) for acceptance evidence.
The owner confirmed all seven scenarios and final acceptance on 2026-12-03
(Asia/Taipei).

## Requirements and durable database

Use Java **21**, Docker, and the Maven wrapper. Java 21 was explicitly selected by
the owner during implementation. Both `local` and `local-auth` now use persistent
PostgreSQL with the Compose defaults documented in [README](../README.md#local-postgresql).
Google authentication remains disabled by default. Enabled authentication requires
both Google credentials; startup rejects incomplete configuration.

For new setups, prefer `docker compose up -d --wait postgres`, then select
`local-auth` and enable authentication. Both profiles share Compose connection
defaults. The commands below retain the earlier separate authentication database
workflow for existing UAT installations; its explicit `DB_*` settings override
Compose defaults without moving or resetting that database.

Create a separate, initially empty local database. This command is for local
use only; the password is a disposable example, not a Google secret:

```sh
docker run -d --name ecospeak-local-auth \
  -e POSTGRES_USER=ecospeak \
  -e POSTGRES_PASSWORD=local-development-only \
  -e POSTGRES_DB=ecospeak \
  -p 127.0.0.1:55433:5432 \
  -v ecospeak-local-auth-data:/var/lib/postgresql/data postgres:17
export DB_URL=jdbc:postgresql://localhost:55433/ecospeak
export DB_USERNAME=ecospeak
export DB_PASSWORD=local-development-only
export SPRING_PROFILES_ACTIVE=local-auth
export ECOSPEAK_AUTH_ENABLED=true
```

The named volume survives container/application restart. Start an existing
container with `docker start ecospeak-local-auth`, rather than repeating `run`.
Use this database only for this app. Flyway applies additive migrations; it does
not transfer existing H2 data or reset any existing PostgreSQL rows. History,
quota reservations and replay records persist along with accounts. Existing
retention still removes expired history; quota rules do not change on restart.
Do not reset shared quota/history to make a UAT test pass.
`prod` can also enable authentication with its PostgreSQL configuration;
production deployment is outside this change.

## Daily local startup after initial setup

Start Docker Desktop, then start the existing database container (do not create
another container each time):

```sh
docker start ecospeak-local-auth
docker exec ecospeak-local-auth pg_isready -U ecospeak -d ecospeak
```

Wait for `accepting connections`. In the **same terminal that starts EcoSpeak**:

```sh
export SPRING_PROFILES_ACTIVE=local-auth
export ECOSPEAK_AUTH_ENABLED=true
export DB_URL=jdbc:postgresql://localhost:55433/ecospeak
export DB_USERNAME=ecospeak
export DB_PASSWORD=local-development-only
export GOOGLE_CLIENT_ID='your-web-client-id'
read -s GOOGLE_CLIENT_SECRET
export GOOGLE_CLIENT_SECRET
./mvnw spring-boot:run
```

After `read`, paste the Google Client Secret and press Enter; the terminal does
not display it. DB_PASSWORD is the database password chosen when creating the
container, not the Google Client Secret. Retain/set OPENAI_API_KEY in the same
launching environment for real generation/audio.

Open **http://localhost:8080/index.html** (including the final `l`). The backend
serves the built frontend; `npm run dev` is only needed for Vite frontend
development. If frontend assets are absent, first build using the Java 21
package command below. Check `http://localhost:8080/api/auth/me`: it must return
`enabled:true`; before login it also returns `authenticated:false` and `user:null`.

New terminals do not inherit exports made in another terminal. If launching
from an IDE, put these variables in its Run Configuration → Environment
variables and restart the application after changes. Never put actual Google
credentials in tracked configuration files.

Stopping/restarting EcoSpeak ends its in-memory login sessions, so sign in again.
Accounts retain the same internal ID in the same database. Container restart
also retains data in `ecospeak-local-auth-data`; keep that volume and datasource.

## Google client and consent setup

Follow [Google's OpenID Connect setup](https://developers.google.com/identity/openid-connect/openid-connect).
In Google Cloud / Google Auth Platform select or create a project. Configure
Branding (app name and support/contact email), Audience, and Data Access for
`openid`, `email`, `profile`. For an external app in Testing, add **both** Google
accounts used for acceptance to the test-user audience. Create an OAuth client
of type **Web application**, not a service account or desktop client.

Register this exact authorized redirect URI for packaged-backend UAT:

```text
http://localhost:8080/login/oauth2/code/google
```

If using Vite development, separately register:

```text
http://localhost:5173/login/oauth2/code/google
```

A different port requires its own exact registration. Keep the same hostname
throughout the flow; `127.0.0.1` and `localhost` are different origins. This
server-side code flow does not need a JavaScript SDK, client secret in Vue, or
broad CORS. No offline/refresh-token or additional Google API scope is requested.
Supply secrets only in the launching process environment or a secret manager:

```sh
export GOOGLE_CLIENT_ID='your-web-client-id'
# Read your client secret interactively; do not paste it into a tracked file.
read -s GOOGLE_CLIENT_SECRET
export GOOGLE_CLIENT_SECRET
# export OPENAI_API_KEY='your-openai-key'
./mvnw clean package -DargLine=-Djava.io.tmpdir=/private/tmp
java -jar target/ecospeak-0.0.1-SNAPSHOT.jar
```

Open `http://localhost:8080/index.html`. Click “Sign in with Google”. The backend
initiates `/oauth2/authorization/google` and handles
`/login/oauth2/code/google`. Success always returns to `/index.html`; cancellation
or failure returns to `/index.html?authError=sign_in_failed`. Arbitrary return
URLs are not used and raw provider/database errors are not rendered.

For Vite, keep the backend on 8080, then in another terminal:

```sh
cd frontend
./node/node node/node_modules/npm/bin/npm-cli.js run dev -- --host localhost --port 5173
```

Alternatively use your installed Node 24 with `npm ci` and `npm run dev`.
Vite proxies `/api`, `/oauth2`, and `/login/oauth2` without changing the public
Host header. Start login on `http://localhost:5173`, finish on the same origin,
and confirm `redirect_uri` in the authorization redirect is the 5173 URI. The
browser's session cookie stays on localhost; do not mix backend and Vite tabs
when checking origin behavior. Use packaged backend startup for canonical UAT.

## Session and API semantics

### Registration capacity

EcoSpeak admits at most **10 registered accounts** per application database.
`AccountService.MAX_REGISTERED_USERS` is hard-coded to `10`; changing it requires
a source change and rebuild. All existing rows count, including owner/test accounts
in that database. Returning Google subjects can sign in at capacity. An existing
database above 10 retains every account and blocks only new registrations.

New subjects rejected at capacity receive no account or authenticated EcoSpeak
session. The callback returns `/index.html?authError=registration_full`, with the
message: “Registration is full. EcoSpeak supports a maximum of 10 registered users.
Existing users can still sign in.” Anonymous learning features remain available.

Admission uses a shared PostgreSQL transaction advisory lock (key
`0x45434F41434354`) around subject lookup, count, and insert. Every application
account-creation path must use AccountService; direct administrative inserts do
not participate. The count persists across restart. No schema migration or
owner-data reset is needed. Deploy all instances together; older versions do not
participate in locking. Rolling back restores unrestricted new registration.

Sessions are held in server memory, rotate their ID at login, expire after
30 minutes of inactivity, and do not survive application restart. Accounts do
survive restart: sign in again to recover the same internal ID. Cookies are
HttpOnly, SameSite=Lax and Secure when the request uses HTTPS. Plain HTTP is
intended only for localhost development; use HTTPS outside localhost.
No remember-me, provider logout or revocation is performed.

`GET /api/auth/me` is no-store JSON with `enabled`, `authenticated`, and `user`.
The user contains only `id`, `email`, `displayName`, `pictureUrl`; subject and
provider tokens are never returned. Anonymous `user` is null. The header reloads
this state on mount and window focus. Account errors can be retried without
blocking generation/history/audio. Profile images use HTTPS only, no referrer,
and a name-based fallback.

Local logout fetches a session-bound token from `GET /api/auth/csrf` and sends
`POST /api/auth/logout` with the returned `headerName`/`token`. Valid logout
returns 204, clears the session cookie and invalidates the session. A forged
POST is rejected; GET does not log out. Fetch a fresh token after expiration or
login. A fresh-token anonymous logout is harmless. Google stays signed in.
Existing generation/audio POSTs need no new CSRF headers. Integration uses
[Spring OIDC login](https://docs.spring.io/spring-security/reference/servlet/oauth2/login/advanced.html)
and [session CSRF protection](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).

## Read-only identity verification

Connect to the **same database** specified by DB_URL above:

```sh
docker exec -it ecospeak-local-auth psql -U ecospeak -d ecospeak
```

For an external database, use psql's PostgreSQL URL equivalent of DB_URL
(remove only the `jdbc:` prefix); supply the same DB_USERNAME and DB_PASSWORD
without committing passwords. Confirm the destination before collecting evidence:

```sql
SELECT current_database(), current_user;
SELECT id, google_subject, email, display_name, profile_picture_url,
       created_at, last_login_at FROM app_user ORDER BY created_at, id;
SELECT google_subject, COUNT(*) FROM app_user
GROUP BY google_subject HAVING COUNT(*) > 1;
SELECT COUNT(*) AS account_count FROM app_user;
```

In the same signed-in browser open `/api/auth/me` and compare `user.id` with
`app_user.id`. Repeat login must keep ID and creation time; last-login advances.
Different subjects, even with matching emails, use distinct IDs. The duplicate
query must return zero rows. Record counts before cancellation and identity/
timestamps before and after application restart. No admin interface is needed.
Keep Google subjects, email, credentials and personal screenshots out of Git;
redact private evidence before sharing.

## Troubleshooting

- Connection to localhost:55433 refused: start Docker Desktop and run
  `docker start ecospeak-local-auth`; check `pg_isready`. The automated test
  container on 55432 is a different database. Create the durable container above
  only if it does not yet exist.
- Sign-in unavailable: check `/api/auth/me`. If `enabled:false`, restart from the
  terminal/IDE configuration containing the auth environment variables. Default
  authentication is disabled. Use `local-auth`, set
  ECOSPEAK_AUTH_ENABLED=true and both GOOGLE_CLIENT_ID/GOOGLE_CLIENT_SECRET.
- Startup rejects H2: enabled authentication needs the persistent PostgreSQL
  datasource. Check active profile and all three DB variables.
- `redirect_uri_mismatch`: compare scheme, hostname, port and full callback path
  in the authorization request with the Web client's registered URI.
- Access denied / test-user error: check the project's audience and both test
  accounts. Retry from EcoSpeak after cancellation; browser Back/closing Google
  without a callback does not register an account.
- Safe sign-in failure: check server/database availability, client credentials,
  system clock, provider availability and that cookies were allowed. Never log
  tokens/secrets or expose raw provider responses to the UI.
- Account status/logout failure: use the visible retry and check connectivity;
  do not assume a failed logout succeeded. Fetch a new CSRF token before retry.
- After restart: sign in again. Session loss is expected; changed internal ID
  indicates the wrong database or a persistence defect.
- Shared allowance exhausted: wait for the displayed reset, or use a separately
  configured disposable UAT database. Do not alter quota behavior or erase data.

## Automated checks

```sh
./mvnw clean package -DargLine=-Djava.io.tmpdir=/private/tmp
# Only run destructive regression tests against an explicitly disposable DB:
DB_URL=jdbc:postgresql://localhost:55432/ecospeak \
DB_USERNAME=ecospeak DB_PASSWORD=ecospeak-test-only RUN_POSTGRES_TESTS=true \
./mvnw test -DargLine=-Djava.io.tmpdir=/private/tmp
```

The test database container used during implementation is `ecospeak-auth-test`
on 55432, separate from the owner UAT database on 55433. Existing PostgreSQL
regression tests may delete history/quota rows. Never point them at owner data.
Mocked-provider/browser tests supplement real Google UAT; they do not constitute
owner acceptance. Disable authentication for rollback and retain the additive
account table; do not rewrite Flyway history or drop accounts.

On macOS, the JVM test argument above avoids the `/var` or `/tmp` symbolic-link
aliases rejected by the existing audio cache safety checks. On other platforms
select a real, writable temporary directory appropriate for that system.
