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
Controller test source is included; build and database integration tests have not yet been executed for this revision. Authentication, Kafka, Angular and AWS EKS deployment are planned. Do not expose this unauthenticated demo to the internet.

## Stop the database
`docker compose down` stops the database while retaining local data. `docker compose down -v` also deletes the local demo data.
