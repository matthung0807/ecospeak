# Design

## Context

Spring Boot serves three static HTML pages: practice, history, and saved dialogue. The practice page owns generation, quota, and unresolved-request recovery; shared JavaScript manages audio preparation and playback. The existing product proposal predates implemented history and audio, while the completed quota change supersedes parts of the older practice baseline. Preserve the implemented flows and the quota change's delta when reconciling acceptance.

## Goals / Non-Goals

**Goals:** Provide a maintainable Vue frontend, consistent theme, repeatable local development and production packaging, and direct access to existing page URLs.

**Non-Goals:** Change backend APIs, quota policies, history retention, audio semantics, or add product features.

## Decisions

- Use Vue 3 with a Vite multi-page build, retaining `index.html`, `history.html`, and `dialogue.html?id=...`. Each entry mounts a page component, with shared dialogue and audio components or composables. This avoids requiring server-side SPA fallback and preserves direct links and navigation; a single routed SPA would add fallback and compatibility complexity.
- Keep API calls same-origin and preserve payload validation, text-only rendering, error and loading states, quota refresh and idempotency recovery, and audio lifecycle cleanup. Vue interpolation renders user and generated text safely; do not use raw HTML. A wholesale behavioral redesign would make regression harder to assess.
- Define shared CSS color tokens with light blue and light green surfaces and accents, and darker foreground and control colors to satisfy contrast. Use shared control styles, responsive layouts, semantic labels and non-color status cues; exact shades are implementation choices subject to the theme spec.
- Build frontend assets into a generated directory copied into the Spring Boot artifact during Maven packaging; document Node/npm requirements and a development server proxy to the backend. Pin dependencies with a lockfile and ensure clean builds do not depend on stale checked-in assets. This keeps the packaged application same-origin; a separately deployed frontend adds unnecessary deployment and CORS complexity.

## Risks / Trade-offs

- [State or audio regressions during rewrite] → Provide the user with a manual integration checklist covering pending, failure, retry, recovery, replacement, and navigation flows.
- [Build tooling increases prerequisites] → Document supported Node/npm versions and clean build commands; verify packaged JAR from a clean checkout.
- [Existing spec conflicts with current quota behavior] → Treat the completed quota delta and current source as acceptance inputs, and reconcile baseline specs separately when that change is archived.
- [Light colors reduce legibility] → Check contrast, keyboard focus, and narrow layouts on all pages.

## Migration Plan

Implement all three Vue entries against existing endpoints, then switch packaging to generated assets in one release. Verify the build and packaged assets, and provide the user with instructions to test direct URLs and frontend integration. Roll back by restoring the prior application artifact and frontend build configuration; no data migration is required.
