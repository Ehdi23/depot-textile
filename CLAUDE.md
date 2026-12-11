# depot-textile

REST API of a point-of-sale (POS) and stock management software for retail stores, first of all
clothing shops in Algeria. A sale at the register updates the stock of the shop immediately, and
each register is closed every evening with a reliable cash report.

`README.md` presents the product: what it does, for whom, and the delivery phases. It holds no
technical content: architecture, decisions and rules belong in this file.

> The project is being bootstrapped. This file describes the target conventions; when code and
> this file disagree, flag it instead of silently following either one.

## Deployment model

This shapes every technical choice, so keep it in mind:

- The API runs **inside the shop**, on one shop computer, with its database on the local disk.
  The registers of the shop reach it over the local network. Nothing may depend on internet
  access: a register must sell even when the connection is down.
- The shop computers run **Windows 8**. This is why the project targets Java 17 and an embedded
  H2 database, and why there is no Docker, Keycloak or PostgreSQL in the shop.
- The user interface (desktop screens, receipt printing, barcode scanner, cash drawer) is a
  separate client and is not in this repository. This repository is backend only.
- A small online server that receives web orders and relays them to the shop is planned for
  phase 3. It does not exist yet; do not design for it beyond what a feature needs.

## Stack

- Java 17 (never use a language feature or API newer than 17), Spring Boot 4.x, Maven through the
  wrapper `./mvnw`
- Spring Modulith, Spring Data JPA (Hibernate), Liquibase
- H2 in file mode in the shops (`store` profile) and in memory for development and tests;
  PostgreSQL only as a portability guard in one integration test
- Spring Security: accounts managed by the API, JWT signed by the installation (HS256)
- Lombok, MapStruct, springdoc-openapi
- JUnit Jupiter, Mockito, AssertJ, Testcontainers
- Checkstyle, JaCoCo and SpotBugs (FindSecBugs) in the build, GitHub Actions for CI

Dependency versions come from the Spring Boot BOM. Do not pin a version the BOM already manages.
Spring Boot 4 differs from 3.x (starter names, Jackson 3, test annotations): check the official
documentation before relying on a 3.x habit. Before adding a dependency or a build plugin, check
that it runs on Java 17: the CI builds with Java 17, so a tool that needs Java 21 passes on a
developer machine and fails there (Checkstyle is capped below 13 for this reason).

## Commands

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local      # run the API (in-memory H2)
./mvnw test                                                  # unit tests (*Test)
./mvnw test -Dtest=SigningKeyStoreTest#createsKeyAndItsDirectoryOnFirstStart  # a single test
./mvnw verify                                                # unit + integration (*IT) + Checkstyle + JaCoCo + SpotBugs
```

`PostgresCompatibilityIT` needs a running Docker daemon (Testcontainers); every other test runs
without Docker. A task is done only when `./mvnw verify` passes.

## Architecture

Root package `com.depottextile` (groupId `com.depottextile`, artifactId `depot-textile`).
One Spring Modulith module per direct sub-package:

| Module         | Responsibility                                                              | Phase |
|----------------|-----------------------------------------------------------------------------|-------|
| `catalog`      | Products, variants (size, colour, other attributes), categories, brands, barcodes, QR shelf labels, product import | 1 (import: 3) |
| `store`        | Stores, their cash registers, store settings, receipt template              | 1     |
| `inventory`    | Stock per variant and per store, stock movements, receptions, counts, alerts, transfers | 1 (receptions, counts, alerts: 3) |
| `sales`        | Sales at the register: cart, held sales, payments, receipt data, returns and cancellations | 1 (returns, discounts: 2) |
| `identity`     | Users, roles, password or PIN, login, token signing and validation          | 2     |
| `cash`         | Register sessions: opening float, cash in and out, closing and its report   | 2     |
| `audit`        | Journal of sensitive actions                                                | 2     |
| `onlineorders` | Online orders, their statuses, WhatsApp confirmation                        | 3     |
| `reporting`    | Sales, stock and margin reports, exports (Excel/CSV, PDF)                   | 3     |
| `shared`       | Cross-cutting code: error handling, configuration                           | —     |

Ask before adding, merging or renaming a module. Suppliers and purchase orders, stock transfers
between stores, backups, customer records and VAT are not placed yet: ask
before building them.

Module rules:

- The module's base package is its public API: the interfaces, records, events and exceptions the
  other modules may use. Everything else goes in one sub-package per layer: `controller`,
  `service`, `repository`, `entity`, `dto`, `mapper`, and `config`, `exception` or `util` when
  needed. A test lives in the package of the class it tests.
- The classes of these sub-packages are public only because the layers call each other. A module
  never imports a type from another module's sub-package. It calls the other module's public API
  or reacts to its events.
- Prefer domain events (`ApplicationEventPublisher`, `@ApplicationModuleListener`) to direct calls
  when the caller does not need the result. A stock change caused by a sale is the exception: it
  must happen in the same transaction as the sale (see the business rules).
- No JPA relation across modules: reference another module's aggregate by id.
- `ModularityTest` runs `ApplicationModules.of(DepotTextileApplication.class).verify()`. Never
  weaken or delete it to make a build pass; fix the dependency.

Inside a module: `controller.XxxController` → `service.XxxService` →
`repository.XxxRepository`. Controllers hold no business logic; services own transactions (`@Transactional` on the service, `readOnly = true` for reads).

## Business rules that must always hold

These are the functional invariants of the product. A change that breaks one of them is a bug,
whatever the tests say. Each rule needs a test when the feature that carries it is written.

Stock:

- Stock is held per variant and per store. The total stock is always computed as the sum of the
  stores; it is never stored and never entered by hand.
- A stock level never changes without a stock movement row recording the type (sale, reception,
  correction, online order, transfer), quantity, store, user, date and the document that caused it.
- A validated sale reduces the stock of the register's own store immediately, in the same
  transaction as the sale.
- A stock level is never negative. A sale, a correction or any other movement that would take a
  stock below zero is refused; at the register, an article without enough stock cannot be sold.

Sales and cash:

- No sale is possible on a register whose cash session is not open.
- Payment is cash (with change computed), card, or a mix of both. No other payment mode.
- Cancelling a sale or refunding an item requires the manager role and records a reason.
- Expected cash at closing = opening float + cash sales + cash in − cash out. The cashier enters
  the counted cash and the difference is kept.
- A closed day cannot be modified, except by an administrator, and that change is audited.

Online orders (phase 3):

- Confirming an order removes its quantities from stock exactly once: confirmation must be
  idempotent. A pending order changes nothing; a delivered order changes nothing more.
- Confirming with insufficient stock is refused with a clear message; the manager decides.
- Cancelling a confirmed order before delivery puts the quantities back in stock.
- Every status change is recorded with date, time and user.

Security and traceability:

- Passwords and PIN codes are stored hashed, never in clear, and never logged.
- Sensitive actions are written to the audit journal with user and date: cancellation, discount,
  stock correction, price change, modification of a closed day.
- Roles are `CASHIER`, `MANAGER`, `ADMIN` (`com.depottextile.identity.Role`); each includes the
  previous one. Check them with `@PreAuthorize("hasRole('MANAGER')")`.

Performance:

- Adding an article by scan must answer in well under a second. Lookups by barcode, QR identifier
  and reference go through an indexed column, never a scan of the table.
- A QR code carries the identifier of the variant. Price and stock are always read from the
  database, never from what is printed on the label.

## Code conventions

- Code, comments, commit messages and documentation are in English.
- No useless comment. Names and small methods explain the code; a comment is kept only for a
  non-obvious why (a constraint, a trap, a decision that must not be undone). In a Java file,
  comment lines never exceed 10 % of the code lines: `python3 config/comments/comment-ratio.py src`
  checks it, and the `comments` job of the CI fails otherwise. Delete comments to pass; never pad
  the file or raise the limit.
- Text shown to the user is French, with Arabic planned. Never hard-code a user-facing message:
  use a message key resolved through Spring's `MessageSource` (`messages_fr.properties`), so a
  language can be added without touching the code.
- Request and response DTOs are Java records. Never expose a JPA entity through a controller.
- Entity ↔ DTO mapping goes through MapStruct mappers (`componentModel = "spring"`), not by hand.
- Constructor injection only, via Lombok `@RequiredArgsConstructor`. No field injection.
- Lombok on entities: `@Getter`, and `@Setter` only where needed. Never `@Data` or
  `@EqualsAndHashCode` on an entity; no `@ToString` over lazy relations.
- Relations are `FetchType.LAZY`. Avoid N+1 with fetch joins or `@EntityGraph`. List endpoints are
  paginated (`Pageable`); never return an unbounded collection.
- Validate input with Bean Validation on the DTO records and `@Valid` in the controller.
- Errors are returned as RFC 9457 `ProblemDetail` from a single `@RestControllerAdvice` in
  `shared`. Throw specific domain exceptions; do not catch-and-swallow.
- Money is Algerian dinar (DZD) in `BigDecimal`, never `double`. Quantities are whole numbers.
  Formatting (thousands separator, "DA") is the client's job, not the API's.
- Timestamps are `Instant`, stored in UTC. A business day (sales of the day, closing) is computed
  in the `Africa/Algiers` time zone, never in the time zone of the JVM.
- Every endpoint carries springdoc annotations sufficient to produce a usable OpenAPI document.

## Database and migrations

- The schema changes only through Liquibase changelogs under `src/main/resources/db/changelog/`,
  in YAML so that the same changeset runs on H2 and PostgreSQL. `spring.jpa.hibernate.ddl-auto`
  stays at `validate`.
- Never edit a changeset that has been merged; add a new one. Each changeset has a rollback when
  Liquibase cannot derive it. A shop database is upgraded in place, with real data in it: a
  changeset must never lose data.
- H2 is the production engine. Do not change the options of the H2 URL in
  `application-store.yml` without reading the comment above it: `StoreRestartIT` guards them.
- If a feature needs SQL that only one of the two engines accepts, say so before writing it.

## Configuration and security

- Profiles: `local` (development and tests: in-memory H2, data under `target/`) and `store`
  (production in the shop: H2 file). Files: `application.yml` + `application-<profile>.yml`.
- Everything an installation must keep lives under `depot-textile.data-dir`: the database, the
  token signing key, and later backups and photos. Never write persistent data elsewhere.
- The signing key is generated on the first start and kept in the data directory
  (`SigningKeyStore`). No secret in the repository, in any profile; the database password of a
  shop comes from the environment.
- Every endpoint requires a valid token unless explicitly listed as public (OpenAPI docs, health).
- Never disable security, CSRF settings or a filter to make a test or a request pass.

## Tests

- Test first: write the failing test, show that it fails, then write the code.
- Unit tests (`*Test`, Surefire): services and domain logic with Mockito and AssertJ, no Spring
  context.
- Integration tests (`*IT`, Failsafe) run on H2 with `@ActiveProfiles("local")`: it is the engine
  of the shops. Use `@ApplicationModuleTest` to test one module in isolation.
- Guards that must stay: `StoreProfileIT` and `StoreRestartIT` (the application starts, and
  starts again, on a shop data directory), `PostgresCompatibilityIT` (the schema stays portable),
  `TokenValidationIT` (real token validation, no mock).
- Secured endpoints are otherwise tested with a mocked JWT (`jwt()` request post-processor).
- Test names describe behaviour (`rejectsSaleWhenRegisterIsClosed`). Assertions use AssertJ.
- JaCoCo fails the build under 80 % line coverage. Do not exclude classes or lower the threshold
  to pass; add the missing tests. The only exclusion is `DepotTextileApplication` (its `main`
  method is never run by a test).
- Checkstyle (`config/checkstyle/checkstyle.xml`) and SpotBugs with FindSecBugs
  (`config/spotbugs/exclude.xml`) have no baseline: fix the code, and ask before relaxing a rule
  or adding an exclusion.
- Do not use `@Disabled`, and do not delete or loosen a failing test, without asking.

## Git

- Never commit or push unless explicitly asked.
- Never commit on `main`. One branch per task: `feat/<short-name>`, `fix/<short-name>`,
  `chore/<short-name>`.
- Conventional Commits: `feat(inventory): add stock movement endpoint`. The scope is the module.
- Changes reach `main` through a squash-merged pull request whose `ci-gate` and `pr-title` checks
  are green. The pull request title follows Conventional Commits, because it becomes the commit.

## CI (GitHub Actions)

`.github/workflows/ci.yml` runs on every pull request and on `main`, with Java 17:

| Stage    | Jobs                                   | Guarantees                                         |
|----------|----------------------------------------|----------------------------------------------------|
| quality  | `checkstyle`, `comments`               | Zero style violation; comments under 10 % of the code |
| security | `secrets`, `dependencies`, `spotbugs`  | No committed secret, vulnerable dependency or insecure API |
| test     | `test`                                 | `./mvnw verify`: tests, module boundaries, coverage |
| build    | `build`                                | The tested jar starts on Windows with the `store` profile, is healthy, and refuses an unauthenticated call |
| —        | `ci-gate`                              | Fails unless every job above succeeded             |

`pr-title.yml` checks the pull request title; its list of scopes must follow the list of modules.
Renovate (`renovate.json`) opens the dependency update pull requests; it is not part of the
pipeline. There is no deploy stage yet: the installer for the shops is not designed.

Rules when editing a workflow:

- `ci-gate` is the only required check of `ci.yml`. GitHub counts a skipped job as green, so a
  new job must be added to `ci-gate.needs`, never made required on its own.
- No `paths:` filter on the workflow triggers: a pull request without a run can never be merged.
- One job answers one question, and its failure says what to fix.
- Cancel superseded runs on pull requests only; a run on `main` always goes to the end.
- Never use `continue-on-error` to hide an unstable job: repair it.
- Least privilege: `contents: read` by default, extra permissions on the job that needs them.
  Use `pull_request`, never `pull_request_target`. Cloud access goes through OIDC, not stored keys.
- Pin actions by commit SHA with the tag in a comment.
- Comment the why: what the job guarantees, and what must not be "fixed" later.
- After editing a workflow, run `actionlint`.
