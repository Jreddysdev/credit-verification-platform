# Credit Verification Platform

A personal engineering lab for synthetic document verification workflows. This is not a credit scoring or lending decision system.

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
docker compose up -d --wait db
mvn test
mvn spring-boot:run
```

In another terminal:

```bash
curl -X POST http://localhost:8080/api/verifications -H 'Content-Type: application/json' -d '{"reference":"DEMO-1234","documentPresent":true}'
curl http://localhost:8080/api/verifications/DEMO-1234
```

Expected: DOCUMENT_PRESENT. Identical submissions return the existing record; conflicting input for the same reference returns 409. Unknown references return 404. Invalid requests return 400.

## Design decisions
The database primary key enforces uniqueness even for concurrent requests. INSERT ON CONFLICT DO NOTHING followed by a read avoids a check-then-insert race under PostgreSQL's default READ COMMITTED isolation. Flyway versions the schema. Parameterized SQL keeps request values separate from SQL syntax.

## Validation status
[CI build #16](https://github.com/Jreddysdev/credit-verification-platform/actions/runs/49984100118) passed 3 controller, 5 database and 2 embedded Kafka tests. The subsequent failure-recovery tests are pending validation. Authentication, Angular and AWS EKS deployment are planned. Do not expose this unauthenticated demo to the internet.

## Stop the database
`docker compose down` stops the database while retaining local data. `docker compose down -v` also deletes the local demo data.

## Event processing
Start the local broker with `docker compose up -d kafka`, then set `EVENTS_ENABLED=true` before running Spring Boot. The outbox publisher sends JSON to verification.completed.v1; the audit consumer uses a database primary key on event_id to suppress duplicate processing. Delivery is at least once, not exactly once. The broker is a single-node, plaintext development instance, not a production cluster. Consumer retries use a fixed one-second backoff with two additional attempts. Invalid JSON and invalid event arguments are classified as non-retryable. Exhausted or non-retryable messages are routed to verification.completed.v1.DLT on the original partition. The recoverer checks the send result before allowing recovery. DLT replay is manual and not implemented; full broker outage recovery remains untested.

Run broker integration tests against a disposable PostgreSQL database using `mvn -Dtest=VerificationKafkaIT test`. Tests use an embedded Kafka broker, not the Compose broker.

## Failure recovery tests
The embedded Kafka suite exercises malformed message routing and a simulated transient consumer failure. The latter uses a Mockito spy to inject a failure before the real consumer runs; it is not a physical database outage test. Use the CI logs to verify results before claiming the recovery behavior is validated.
