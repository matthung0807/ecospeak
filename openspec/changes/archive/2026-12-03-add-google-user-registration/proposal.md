# Proposal

## Why

EcoSpeak currently has no user identity or login state. Google registration and authentication will establish durable user accounts as a foundation for future multi-user work while preserving anonymous access to all current features.

## What Changes

- Add Google-only OpenID Connect sign-in with automatic first-login registration, durable internal IDs, and unique Google `sub` identities.
- Store email, display name, optional picture URL, creation time, and last successful login time; reuse accounts on subsequent sign-ins.
- Add server-side login sessions, current-user information, local sign-out, and graceful authentication failure handling.
- Add sign-in and account controls to the existing Vue header on all three pages, preserving the current theme and accessibility.
- Document Google configuration, durable local database setup, verification queries, and manual UAT-01 through UAT-07.
- Keep implementation completion separate from explicit product-owner acceptance.

## Capabilities

### New Capabilities

- `user-authentication`: Google registration, persistent identity, session lifecycle, account UI, failure behavior, and configuration/acceptance instructions.

### Modified Capabilities

None. Existing feature contracts remain unchanged. This is a proposed delta, not a claim that authentication already exists in baseline specifications.

## Impact

- Backend: add Boot-managed Spring Security OAuth2 client integration, user JPA persistence, a Flyway migration, session/current-user/logout endpoints, and targeted security configuration.
- Frontend: extend `frontend/src/App.vue` with shared account controls and existing styles; support OAuth paths during Vite development.
- Configuration: environment-supplied credentials and an explicit persistent local PostgreSQL profile; retain the existing temporary default local profile for authentication-disabled development.
- Tests/docs: identity, security/session, migration, persistence, and existing-feature regression coverage; delegated Playwright MCP browser checks and owner-run real Google UAT.
- Excluded: other identity providers, passwords, profile editing, deletion/deactivation, RBAC, feature access restrictions, user data isolation, new quota/rate/cost controls, administration, payments, subscriptions, and production deployment. Current global quotas/history/audio behavior remains unchanged.
