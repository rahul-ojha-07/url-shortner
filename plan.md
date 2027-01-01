# LinkSnap development plan

**Next up — Phase 4.** Start with cache consistency ([#48](https://github.com/rahul-ojha-07/url-shortner/issues/48)) and the analytics query ([#9](https://github.com/rahul-ojha-07/url-shortner/issues/9)). They can run in parallel. Prepare the Flyway baseline ([#52](https://github.com/rahul-ojha-07/url-shortner/issues/52)) before adding tables or indexes. Keep CI, Docker, infrastructure and deployment changes on hold.

Backlog snapshot on 2027-01-01 at `9367b1f` · [95 open issues](https://github.com/rahul-ojha-07/url-shortner/issues) · 86 work items and 9 tracking epics. Each work item has one primary phase below. Phase numbers preserve the original plan. GitHub milestones track releases separately.

## Where we are

| Phase | Status | Scope |
| --- | --- | --- |
| 1 · Core fixes | Complete | Redirect latency, atomic clicks, validation, analytics ownership, repository hygiene, creation quotas and Redis fallback |
| 2 · Application security | Application work complete | Alias collisions, API errors, authentication quotas and HTTPS/CORS. Environment separation remains on hold. |
| 3 · Testing and automation | Pending, partly on hold | Run local regression work alongside Phase 4. Defer CI and container tooling. |
| 4 · Scalability and architecture | **Start here** | Query cost, cache correctness, schema evolution, failure recovery and backups |
| 5 · Link management | Delivered | Editing, soft deletion, pause/resume, expiration and dashboard pagination. Verify overlapping tickets in Phase 7. |

## Phase 4 — Scalability and architecture

| Order | Work | Evidence required before closing |
| --- | --- | --- |
| 4A | [#48](https://github.com/rahul-ojha-07/url-shortner/issues/48) · Cache consistency | Reproduce a cold read racing an update, rollback, Redis failure and recovery. Verify no stale redirects or new clicks after pause or deletion. |
| 4A | [#9](https://github.com/rahul-ojha-07/url-shortner/issues/9) · Latest 20 clicks | Query only 20 rows ordered by timestamp and ID descending. Verify empty, tied and long histories, unchanged totals and a MySQL query plan supporting the lookup. |
| 4B | [#52](https://github.com/rahul-ojha-07/url-shortner/issues/52) · Flyway migrations | Baseline the existing Phase 5 schema. Verify a fresh database and an upgrade from a populated copy, including existing owners, aliases, expiry and click history. Replace automatic Hibernate updates with startup validation. Run both upgrades twice and confirm the second run makes no changes. |
| 4C | [#80](https://github.com/rahul-ojha-07/url-shortner/issues/80) · Outages and recovery | Bound response times with Redis unavailable and a stalled click worker. Check dropped-event reporting, recovery without restart and cache refill. |
| Hold | [#90](https://github.com/rahul-ojha-07/url-shortner/issues/90) · MySQL backups | When DevOps resumes, restore a backup to an isolated database and reconcile row counts and sample links before relying on it. |

**Cache decision.** Phase 5 evicts under the database write lock before commit. An eviction failure rolls back the update. The issue asks for post-commit invalidation. Test the existing behavior first and reconcile that timing requirement explicitly. Moving eviction alone can leave a window for stale redirects. Keep the issue open until the chosen approach satisfies the agreed criteria.

**Schema decision.** The application still uses Hibernate `ddl-auto=update`. Use a disposable MySQL copy for the migration rehearsal. Route any new index required by the analytics query through Flyway. Leave live databases and deployment settings untouched.

## Phase 3 — Testing and automation

Run these checks alongside the code they protect. Reuse [the current test setup](url-shortner-backend/README.md) and close gaps in existing tests first.

- [ ] [#74](https://github.com/rahul-ojha-07/url-shortner/issues/74) · Parameterize link validation, key generation and expiration boundaries with deterministic inputs.
- [ ] [#76](https://github.com/rahul-ojha-07/url-shortner/issues/76) · Cover signed-out visitors, owners, other accounts and expired credentials across protected APIs and public redirects.
- [ ] [#78](https://github.com/rahul-ojha-07/url-shortner/issues/78) · Repeat MySQL click and alias races with isolated data. Reconcile event totals, one winning destination and cache contents after each run.
- [ ] [#82](https://github.com/rahul-ojha-07/url-shortner/issues/82) and [#84](https://github.com/rahul-ojha-07/url-shortner/issues/84) · Extend Angular tests. Automate registration, sign-in, creation, redirect and analytics verification before adding edit, pause, restore, expiry and pagination. Use isolated data, bounded waits and sanitized failure traces.

**On hold** — [#75](https://github.com/rahul-ojha-07/url-shortner/issues/75) Testcontainers, [#77](https://github.com/rahul-ojha-07/url-shortner/issues/77) GitHub Actions, [#79](https://github.com/rahul-ojha-07/url-shortner/issues/79) Sonar quality gates and [#81](https://github.com/rahul-ojha-07/url-shortner/issues/81) JaCoCo reporting. Resume when build and DevOps work is back in scope. A successful manual browser run is useful evidence for designing the automated suite.

## Phase 6 — Reliability, security and API contracts

The earlier Phase 6 proposal repeated Phase 3 and 4 tickets. Those tickets stay in their original phases. Prioritize the remaining account-security work here.

| Batch | Issues | Completion check |
| --- | --- | --- |
| Sessions and recovery | [#68](https://github.com/rahul-ojha-07/url-shortner/issues/68) refresh token rotation, [#70](https://github.com/rahul-ojha-07/url-shortner/issues/70) password reset, [#69](https://github.com/rahul-ojha-07/url-shortner/issues/69) email verification | Reject expired and reused tokens, verify revocation and avoid revealing account existence. Use a test mail sink. |
| Data protection | [#73](https://github.com/rahul-ojha-07/url-shortner/issues/73) analytics retention, [#71](https://github.com/rahul-ojha-07/url-shortner/issues/71) abuse reporting | Verify retention boundaries and authorized review. Define what happens to aggregate counts before removing events. |
| Link reliability | [#50](https://github.com/rahul-ojha-07/url-shortner/issues/50) configurable cache TTL, [#54](https://github.com/rahul-ojha-07/url-shortner/issues/54) bounded dependency failures, [#65](https://github.com/rahul-ojha-07/url-shortner/issues/65) idempotent creation | Preserve the expiration cap. Test timeouts, retries and repeated submissions without duplicate links or clicks. |
| API evolution | [#60](https://github.com/rahul-ojha-07/url-shortner/issues/60) API versioning, [#62](https://github.com/rahul-ojha-07/url-shortner/issues/62) OpenAPI | Document compatibility and verify Angular against the versioned endpoints. Keep public short URLs stable. |
| Maintenance | [#64](https://github.com/rahul-ojha-07/url-shortner/issues/64) expired mapping cleanup | Verify bounded batches, key reservation, history preservation and continued 410 behavior against the agreed retention policy. |

## Phase 7 — Dashboard and user experience

**Verify Phase 5 overlap first.** These tickets remain open. Compare the current implementation with each acceptance criterion and add missing tests before deciding whether more code is needed.

- [ ] [#14](https://github.com/rahul-ojha-07/url-shortner/issues/14) · Check that private destination paths, queries and fragments never appear in external icon requests.
- [ ] [#51](https://github.com/rahul-ojha-07/url-shortner/issues/51) and [#57](https://github.com/rahul-ojha-07/url-shortner/issues/57) · Test copy success and failure, keyboard confirmation, cancellation and repeated clicks on destructive actions.
- [ ] [#59](https://github.com/rahul-ojha-07/url-shortner/issues/59) · Check long URLs and all controls at 320 px and desktop widths with touch and keyboard.
- [ ] [#63](https://github.com/rahul-ojha-07/url-shortner/issues/63) · Verify the existing dashboard DTO serialization excludes owner and event relationships and matches Angular.

**Then improve the workflow.** Start with [#13](https://github.com/rahul-ojha-07/url-shortner/issues/13) selected-link analytics, including reload and manual lookup. Follow with [#55](https://github.com/rahul-ojha-07/url-shortner/issues/55) missing and expired pages, [#49](https://github.com/rahul-ojha-07/url-shortner/issues/49) alias availability, [#61](https://github.com/rahul-ojha-07/url-shortner/issues/61) account settings, [#53](https://github.com/rahul-ojha-07/url-shortner/issues/53) loading states and [#47](https://github.com/rahul-ojha-07/url-shortner/issues/47) themes. Preserve HTTP statuses, server-side alias checks and accessible controls.

## Phase 8 — Advanced analytics

1. **Build the shared report first.** [#36](https://github.com/rahul-ojha-07/url-shortner/issues/36) click charts and [#37](https://github.com/rahul-ojha-07/url-shortner/issues/37) date filters. Use one timezone and range definition for buckets and totals. Include empty intervals and test daylight-saving boundaries.
2. **Decide what to collect.** Apply the Phase 6 retention policy before [#38](https://github.com/rahul-ojha-07/url-shortner/issues/38) unique visitor estimates, [#39](https://github.com/rahul-ojha-07/url-shortner/issues/39) country, [#40](https://github.com/rahul-ojha-07/url-shortner/issues/40) browser and OS, [#41](https://github.com/rahul-ojha-07/url-shortner/issues/41) device class, [#42](https://github.com/rahul-ojha-07/url-shortner/issues/42) referring domains, [#45](https://github.com/rahul-ojha-07/url-shortner/issues/45) bot filtering and [#46](https://github.com/rahul-ojha-07/url-shortner/issues/46) UTM reporting. Document missing data and avoid collecting unnecessary identifiers.
3. **Reuse the filters.** [#43](https://github.com/rahul-ojha-07/url-shortner/issues/43) top links and [#44](https://github.com/rahul-ojha-07/url-shortner/issues/44) CSV export. Compare exported rows, charts and totals against the same seeded events. Test cross-account isolation and spreadsheet-safe output.

## Phase 9 — Advanced link management

- [ ] [#28](https://github.com/rahul-ojha-07/url-shortner/issues/28) QR downloads, [#33](https://github.com/rahul-ojha-07/url-shortner/issues/33) folders and tags, [#34](https://github.com/rahul-ojha-07/url-shortner/issues/34) CSV import. Validate each imported row and preserve owner boundaries.
- [ ] [#29](https://github.com/rahul-ojha-07/url-shortner/issues/29) passwords, [#31](https://github.com/rahul-ojha-07/url-shortner/issues/31) click limits, then [#30](https://github.com/rahul-ojha-07/url-shortner/issues/30) single-use links. Enforce limits atomically at redirect time. The asynchronous analytics counter cannot guarantee exactly one successful redirect. Race simultaneous requests against warm and cold links.
- [ ] [#35](https://github.com/rahul-ojha-07/url-shortner/issues/35) verified custom domains. Define tenant isolation and ownership checks first. DNS, certificate and deployment work stays on hold.

## Phase 10 — Advanced platform

- [ ] [#108](https://github.com/rahul-ojha-07/url-shortner/issues/108) scoped API keys and [#113](https://github.com/rahul-ojha-07/url-shortner/issues/113) role-based workspaces. Define a permissions matrix and test revocation and tenant boundaries before expanding access.
- [ ] [#109](https://github.com/rahul-ojha-07/url-shortner/issues/109) signed webhooks and [#111](https://github.com/rahul-ojha-07/url-shortner/issues/111) live analytics. Verify delivery retries, duplicate handling and authorization after access changes.
- [ ] [#106](https://github.com/rahul-ojha-07/url-shortner/issues/106) device or country routing and [#107](https://github.com/rahul-ojha-07/url-shortner/issues/107) weighted destinations. Test fallback destinations and prevent one visitor's cached route from being served to another.
- [ ] [#112](https://github.com/rahul-ojha-07/url-shortner/issues/112) dynamic QR campaigns and [#110](https://github.com/rahul-ojha-07/url-shortner/issues/110) branded domain management. Build on Phase 9 QR and verified domain support.

## Phase 11 — Documentation and release readiness

Keep documentation current with each change. Review [the README](README.md), [API guide](docs/api.md) and [architecture notes](docs/architecture.md) before adding new material.

| Track | Remaining work |
| --- | --- |
| Product and examples | [#93](https://github.com/rahul-ojha-07/url-shortner/issues/93) screenshots or demo, [#94](https://github.com/rahul-ojha-07/url-shortner/issues/94) features by role, [#99](https://github.com/rahul-ojha-07/url-shortner/issues/99) runnable API examples |
| Architecture | [#95](https://github.com/rahul-ojha-07/url-shortner/issues/95) request flow, [#96](https://github.com/rahul-ojha-07/url-shortner/issues/96) entity relationships, [#97](https://github.com/rahul-ojha-07/url-shortner/issues/97) technology trade-offs, [#100](https://github.com/rahul-ojha-07/url-shortner/issues/100) key generation and cache behavior |
| Project status | [#103](https://github.com/rahul-ojha-07/url-shortner/issues/103) operational limitations, [#104](https://github.com/rahul-ojha-07/url-shortner/issues/104) milestone roadmap, [#105](https://github.com/rahul-ojha-07/url-shortner/issues/105) license after owner selection |
| Evidence-dependent | [#86](https://github.com/rahul-ojha-07/url-shortner/issues/86) reproducible benchmarks before [#101](https://github.com/rahul-ojha-07/url-shortner/issues/101) published results. Wait for a live demo for [#92](https://github.com/rahul-ojha-07/url-shortner/issues/92), a clean Docker run for [#98](https://github.com/rahul-ojha-07/url-shortner/issues/98) and verified CI for [#102](https://github.com/rahul-ojha-07/url-shortner/issues/102). |

### DevOps hold

Resume only when requested. The held items in Phases 2–4 and 9–11 retain their place. The remaining operational work is grouped here in dependency order.

1. [#85](https://github.com/rahul-ojha-07/url-shortner/issues/85) environment separation, [#12](https://github.com/rahul-ojha-07/url-shortner/issues/12) runtime API origin, [#56](https://github.com/rahul-ojha-07/url-shortner/issues/56) readiness and liveness, [#83](https://github.com/rahul-ojha-07/url-shortner/issues/83) Compose health checks.
2. [#58](https://github.com/rahul-ojha-07/url-shortner/issues/58) request and worker log correlation, [#89](https://github.com/rahul-ojha-07/url-shortner/issues/89) monitoring and [#91](https://github.com/rahul-ojha-07/url-shortner/issues/91) dependency updates.
3. [#87](https://github.com/rahul-ojha-07/url-shortner/issues/87) versioned release images, then [#88](https://github.com/rahul-ojha-07/url-shortner/issues/88) public demo. Verify backup restoration and production settings before any live release.

## Delivery rules

- Start with a failing regression test, implement the smallest fix, then refactor shared logic. For existing behavior, verify it against the issue before changing it.
- Run targeted tests and the affected full suites. Use real MySQL and Redis for locking, cache and query-plan claims. Record skipped checks.
- Prefer one commit per issue under Rahul Ojha. Group tightly coupled changes when necessary and reference every affected issue.
- After verification, push the fix, comment with the commit and test evidence, and close the issue. Leave partial work open with the remaining acceptance criteria.
- Close tracking epics only after verifying their children. Track [#15](https://github.com/rahul-ojha-07/url-shortner/issues/15) link management, [#16](https://github.com/rahul-ojha-07/url-shortner/issues/16) analytics, [#17](https://github.com/rahul-ojha-07/url-shortner/issues/17) experience, [#18](https://github.com/rahul-ojha-07/url-shortner/issues/18) engineering, [#19](https://github.com/rahul-ojha-07/url-shortner/issues/19) security, [#20](https://github.com/rahul-ojha-07/url-shortner/issues/20) quality, [#21](https://github.com/rahul-ojha-07/url-shortner/issues/21) DevOps, [#22](https://github.com/rahul-ojha-07/url-shortner/issues/22) documentation and [#23](https://github.com/rahul-ojha-07/url-shortner/issues/23) advanced features.
