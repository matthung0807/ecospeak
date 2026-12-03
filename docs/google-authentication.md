# Google sign-in: local setup

EcoSpeak registers an account automatically after valid Google OpenID Connect
sign-in. All learning features require a registered session. Each account has
independent generation allowance and private history/audio; retries are account-scoped.
See [current access behavior and migration](registered-user-access.md).
Implementation verification and owner acceptance are separate; use the
[manual UAT record](google-authentication-uat.md) for acceptance evidence.
The owner confirmed the original sign-in scenarios on 2026-12-03 (Asia/Taipei).
The owner tested and approved the registered-user frontend UI on 2026-12-04;
see the [frontend acceptance record](registered-user-access.md#frontend-ui-acceptance).

## Requirements and durable database

Use Java **21**, Docker, and the Maven wrapper. Java 21 was explicitly selected by
the owner during implementation. Both `local` and `local-auth` now use persistent
PostgreSQL with the Compose defaults documented in [README](../README.md#local-postgresql).
Google authentication remains disabled by default. Enabled authentication requires
both Google credentials; startup rejects incomplete configuration.

Use the Compose `postgres` service for both profiles:

```sh
docker compose up -d --wait postgres
docker compose exec postgres pg_isready -U ecospeak -d ecospeak
```

The default connection is `jdbc:postgresql://localhost:5432/ecospeak`, username
`ecospeak`, password `ecospeak-local-only` (development only). The Compose health
check waits for PostgreSQL readiness. Accounts, history, quota reservations and
replay records persist in the named `postgres-data` volume across application
restart, container restart, and container recreation. Existing history retention
still applies. Flyway applies migrations without transferring records from a
different database or resetting existing rows. Keep the volume and datasource;
do not reset shared data to make a UAT test pass.

`prod` can also enable authentication with its PostgreSQL configuration;
production deployment is outside this local setup.

## Daily local startup

Start Docker Desktop, then run from the project root:

```sh
docker compose up -d --wait postgres
docker compose exec postgres pg_isready -U ecospeak -d ecospeak
```

In the **same terminal that starts EcoSpeak**, use the default connection and
supply Google credentials:

```sh
unset DB_URL DB_USERNAME DB_PASSWORD
export SPRING_PROFILES_ACTIVE=local-auth
export ECOSPEAK_AUTH_ENABLED=true
export GOOGLE_CLIENT_ID='your-web-client-id'
read -s GOOGLE_CLIENT_SECRET
export GOOGLE_CLIENT_SECRET
./mvnw spring-boot:run
```

After `read`, paste the Google Client Secret and press Enter; the terminal does
not display it. Retain/set OPENAI_API_KEY in the same launching environment for
real generation/audio. Building or packaging with tests first requires the
separate test database described under [Automated checks](#automated-checks).

### Connection overrides

`DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` override the application defaults.
Docker Compose does not update the application's environment. Clear stale
exports with the `unset` command above when using the standard setup. In an IDE,
remove stale values from its Run Configuration → Environment variables as well.
Check explicit `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and
`SPRING_DATASOURCE_PASSWORD` variables, JVM `-Dspring.datasource.*` properties,
and `--spring.datasource.*` launch arguments if the app still uses another
connection. Restart EcoSpeak after changing its launch environment.

For an intentional port override, set both the Compose host port and app URL:

```sh
export LOCAL_DB_PORT=55435
docker compose up -d --wait postgres
export DB_URL=jdbc:postgresql://localhost:55435/ecospeak
```

Keep the same LOCAL_DB_PORT for subsequent Compose commands. For a custom initial
database password, set LOCAL_DB_PASSWORD before starting Compose and set the
application's DB_PASSWORD to the same value. PostgreSQL initializes passwords
only on an empty volume; changing LOCAL_DB_PASSWORD does not update an existing
database's password. DB_PASSWORD is the database password, not the Google Client
Secret. Changing DB_URL selects a database; it does not transfer existing accounts
or other records. Removing obsolete setup instructions does not remove any
existing container or volume.

Open **http://localhost:8080/index.html**. The backend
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
also retains data in `postgres-data`; keep that volume and datasource.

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
Existing users can still sign in.” Unauthenticated learning features remain locked.

Admission uses a shared PostgreSQL transaction advisory lock (key
`0x45434F41434354`) around subject lookup, count, and insert. Every application
account-creation path must use AccountService; direct administrative inserts do
not participate. The count persists across restart. The registration cap itself needs no owner-data reset. Registered-user access
uses the forward-only V3 ownership migration; see the linked migration runbook. Deploy all instances together; older versions do not
participate in locking. Never roll back to an anonymous build over owned data; use the linked rollback runbook.

Sessions are held in server memory, rotate their ID at login, expire after
30 minutes of inactivity, and do not survive application restart. Accounts do
survive restart: sign in again to recover the same internal ID. Cookies are
HttpOnly, SameSite=Lax and Secure when the request uses HTTPS. Plain HTTP is
intended only for localhost development; use HTTPS outside localhost.
No remember-me, provider logout or revocation is performed.

`GET /api/auth/me` is no-store JSON with `enabled`, `authenticated`, and `user`.
The user contains only `id`, `email`, `displayName`, `pictureUrl`; subject and
provider tokens are never returned. Anonymous `user` is null. The header reloads
this state on mount and window focus. Account errors can be retried while learning remains locked until identity is confirmed. Profile images use HTTPS only, no referrer,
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

Connect to the **same database** used by EcoSpeak (the Compose default unless
you deliberately set DB_URL):

```sh
docker compose exec postgres psql -U ecospeak -d ecospeak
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

- Connection refused: run `docker compose up -d --wait postgres`, inspect
  `docker compose ps`, and check `docker compose exec postgres pg_isready -U ecospeak -d ecospeak`.
  The default host port is 5432. If the error names another port, check the
  launching terminal/IDE's DB_URL and explicit Spring datasource overrides;
  clear stale values or match the intentional Compose port override, then restart
  EcoSpeak. The postgres-test service is a separate disposable database.
- Password authentication failed: verify DB_USERNAME/DB_PASSWORD and explicit
  Spring overrides against the credentials used when postgres-data was first
  initialized. Changing Compose environment values does not reset that password.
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

Start the separate disposable Compose test service before any Maven command
that runs database-backed tests. This example explicitly overrides the default
test port 55432 with 55434 and matches TEST_DB_URL:

```sh
export TEST_DB_PORT=55434
docker compose --profile test up -d --wait postgres-test
export TEST_DB_URL=jdbc:postgresql://localhost:55434/ecospeak_test
export TEST_DB_USERNAME=ecospeak_test
export TEST_DB_PASSWORD=ecospeak-test-only
./mvnw clean package -DargLine=-Djava.io.tmpdir=/private/tmp
# Optional rerun using the same disposable test configuration:
./mvnw test -DargLine=-Djava.io.tmpdir=/private/tmp
```

The service uses disposable tmpfs storage and never mounts postgres-data. Tests
allocate isolated schemas in ecospeak_test and reject database names without the
`_test` suffix. TEST_DB_* settings are separate from application DB_* settings;
never point tests at owner/development/production data. Keep TEST_DB_PORT for
later Compose commands; if choosing another port, match TEST_DB_URL to it.

Mocked-provider/browser tests supplement real Google UAT; they do not constitute
owner acceptance. Disable authentication for rollback and retain the additive
account table; do not rewrite Flyway history or drop accounts.

On macOS, the JVM test argument above avoids the `/var` or `/tmp` symbolic-link
aliases rejected by the existing audio cache safety checks. On other platforms
select a real, writable temporary directory appropriate for that system.
