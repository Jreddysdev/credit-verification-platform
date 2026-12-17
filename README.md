# Credit Verification Platform

A personal engineering lab for synthetic document verification workflows. This is not a credit scoring or lending decision system.

## Architecture and implementation

`Angular → Nginx → Spring Boot → PostgreSQL → transactional outbox → Kafka → idempotent audit consumer`

**Verified:** [Build #66](https://github.com/Jreddysdev/credit-verification-platform/actions/runs/49995227596) passed backend, frontend, browser and container/load jobs. See the benchmark below and the companion [observability lab](https://github.com/Jreddysdev/sre-observability-lab).

## Current implementation
- Java 21, Spring Boot REST API, Bean Validation
- PostgreSQL persistence using JdbcTemplate and Flyway
- Unique reference constraint and transactional duplicate handling
- Actuator health and Prometheus metrics
- MockMvc controller tests and local database Compose configuration

## Run locally
Prerequisites: JDK 21, Maven, Docker Compose. Set a local password in your shell (do not commit it).

```bash
export POSTGRES_PASSWORD='local-demo-only-change-me'
export JWT_SECRET=$(openssl rand -hex 32)
docker compose up -d --wait db
mvn test
mvn spring-boot:run
```

In another terminal with the same JWT_SECRET exported:

```bash
TOKEN=$(python3 scripts/dev-token.py WRITER)
curl -X POST http://localhost:8080/api/verifications -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"reference":"DEMO-1234","documentPresent":true}'
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/verifications/DEMO-1234
```

Expected: DOCUMENT_PRESENT. Identical submissions return the existing record; conflicting input for the same reference returns 409. Unknown references return 404. Invalid requests return 400.

## Design decisions
The database primary key enforces uniqueness even for concurrent requests. INSERT ON CONFLICT DO NOTHING followed by a read avoids a check-then-insert race under PostgreSQL's default READ COMMITTED isolation. Flyway versions the schema. Parameterized SQL keeps request values separate from SQL syntax.

## Validation status
[CI build #20](https://github.com/Jreddysdev/credit-verification-platform/actions/runs/49984436902) passed 12 tests, including Kafka recovery. CI build #29 passed the security revision after enabling observability in the integration test context. Build #28 exposed a missing Prometheus endpoint in that test context. The Angular dashboard source is now included; the Angular production build passed in [CI build #41](https://github.com/Jreddysdev/credit-verification-platform/actions/runs/49987327401). Browser and container/load tests subsequently passed in build #66. AWS EKS deployment remains planned. Do not expose this local demo directly to the internet.

## Stop the database
`docker compose down` stops the database while retaining local data. `docker compose down -v` also deletes the local demo data.

## Event processing
Start the local broker with `docker compose up -d kafka`, then set `EVENTS_ENABLED=true` before running Spring Boot. The outbox publisher sends JSON to verification.completed.v1; the audit consumer uses a database primary key on event_id to suppress duplicate processing. Delivery is at least once, not exactly once. The broker is a single-node, plaintext development instance, not a production cluster. Consumer retries use a fixed one-second backoff with two additional attempts. Invalid JSON and invalid event arguments are classified as non-retryable. Exhausted or non-retryable messages are routed to verification.completed.v1.DLT on the original partition. The recoverer checks the send result before allowing recovery. DLT replay is manual and not implemented; full broker outage recovery remains untested.

Run broker integration tests against a disposable PostgreSQL database using `mvn -Dtest=VerificationKafkaIT test`. Tests use an embedded Kafka broker, not the Compose broker.

## Failure recovery tests
The embedded Kafka suite exercises malformed message routing and a simulated transient consumer failure. The latter uses a Mockito spy to inject a failure before the real consumer runs; it is not a physical database outage test. Use the CI logs to verify results before claiming the recovery behavior is validated.

## API security
Spring Security validates HS256 bearer tokens, issuer, audience, expiry and role claims. READER can retrieve records, WRITER can create and retrieve, MONITOR can scrape Prometheus, and health is public. All other routes are denied. The signing key is supplied through JWT_SECRET; the local script creates 15-minute demo tokens and is not a login service. The CI key is disposable and must never be used outside CI. Production deployment should use a managed OIDC issuer with asymmetric keys, TLS and secret management. Run security tests with `mvn -Dtest=VerificationSecurityIT test` against a disposable database. Monitoring configuration in the separate SRE repository needs a MONITOR token before scraping this revision.

## Angular dashboard
With the backend running locally and the same JWT_SECRET available in a terminal, generate a development token using `python3 scripts/dev-token.py WRITER`. In a separate terminal run:

```bash
cd frontend
npm install
npm start
```
Open http://127.0.0.1:4200 and paste the token into API session. Submit or retrieve a synthetic reference. The development proxy forwards /api to localhost:8080; the token stays in component memory. Node.js 22 (22.12 or later) is required. The dashboard does not implement a production login flow or persistent token storage. Run `npm run build` to compile the frontend.

## Browser testing
From frontend, run npm install and npx playwright install chromium. Run npm run test:ui for isolated UI tests with mocked HTTP responses. With a disposable PostgreSQL database and the backend running on port 8080, export the same JWT_SECRET used by the backend and run npm run test:e2e. These tests create synthetic records. GitHub Actions provisions its own database and runs the browser suites independently; Kafka is disabled in the browser job and tested separately. Failure traces and backend logs are retained as CI artifacts. Dependency lockfile and production identity provider remain outstanding.

## Containerized full stack
For a disposable local environment, export POSTGRES_PASSWORD and JWT_SECRET as shown above, then run:

```bash
docker compose --profile fullstack up -d --build
curl -fsS http://127.0.0.1:8080/actuator/health
```
Open http://127.0.0.1:8088 and paste a short-lived WRITER token from the local script. Nginx serves the compiled Angular application and proxies /api to Spring Boot. Kafka uses separate internal and host listeners; PostgreSQL and Kafka are local development instances. Host ports bind to loopback. No AWS resources are required.

## Performance testing
Run only against a disposable local stack, never against production. After startup and a successful health check, generate a token and a new run identifier:

```bash
export LOAD_TOKEN=$(python3 scripts/dev-token.py WRITER)
export RUN_ID=$(python3 -c 'import secrets; print(secrets.token_hex(4).upper())')
docker compose --profile load run --rm load
```
The k6 scenario ramps to 5 then 10 virtual users over 40 seconds. Each iteration creates and retrieves a unique synthetic record. Initial acceptance targets: p95 HTTP latency below 500 ms, HTTP failure rate below 1%, and check success above 99%. These are targets, not benchmark results. CI also checks that every outbox event was published and consumed before tearing down the disposable stack. Use CI artifacts for actual measurements. This is a small local benchmark, not a production capacity or availability claim.

Stop containers with docker compose --profile fullstack --profile load down. Adding -v deletes the local database volume; only use it for disposable test data.

## CI environment troubleshooting
Build #46 passed all 19 backend tests and Angular compilation, but Chromium installation failed because ubuntu-latest resolved to an unsupported OS for the pinned Playwright version. CI runners are now explicitly pinned to Ubuntu 24.04; the corrective build and container/load job subsequently passed.

## Measured local benchmark (December 17, 2026 UTC)
[CI build #56, container-load job](https://github.com/Jreddysdev/credit-verification-platform/actions/runs/49988019027) passed its 40-second, 10-peak-VU test: 1,728 HTTP requests, 43.04 requests/s, 864 iterations, p50 2.06 ms, mean 2.46 ms, p90 3.88 ms, p95 4.95 ms, max 101.16 ms, zero HTTP failures, 3,456/3,456 checks passed, and 864/864 outbox events eventually processed. The overall workflow failed its separate browser job; this does not invalidate the successful container job. Build #58 passed both browser tests but encountered Maven Central HTTP 429 in the Docker build and an asynchronous empty-result race in the Kafka integration test. Subsequent commits add bounded Maven retries and poll using a list assertion; build #66 passed. These are local CI measurements, not production capacity claims.

## AWS integration
The companion [Terraform repository](https://github.com/Jreddysdev/terraform-cloud-platform) defines the network and opt-in private ECR repositories for the API and web images. AWS deployment, IAM federation, EKS, RDS and managed Kafka are not provisioned. No cloud apply is part of CI.

## Optional AWS image publication
The Publish ECR images workflow is manual only and restricted to main. Configure the aws-publish GitHub environment with required approval and main-only deployment branch restrictions, plus AWS_PUBLISH_ROLE_ARN and AWS_REGION variables, after authorized Terraform provisioning. The workflow uses short-lived OIDC credentials and immutable commit SHA image tags. It performs controller tests and Angular compilation before publishing; review full CI results before dispatching. Do not dispatch until authorized; no images have been pushed. An immutable tag already published cannot be overwritten.
