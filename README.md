# FlowForge Backend

Zapier-style workflow automation backend. Users create **teams**, build **workflows** out of ordered **steps**
(trigger, HTTP request, condition, delay, action) and run them **asynchronously through Apache Kafka**.
Redis caches workflow definitions and analytics. SQL Server is the source of truth.

Java 21 · Spring Boot 3.5 · Spring Security + JWT · Spring Data JPA (SQL Server) · Kafka · Redis · Springdoc OpenAPI

## Architecture

```
                         +-----------------------------+
 Next.js / Swagger  -->  |  REST controllers (JWT)     |
                         +--------------+--------------+
                                        | services (authorization, validation)
              +-------------------------+--------------------------+
              |                                                    |
     SQL Server (JPA)                                       Redis (Spring Cache)
  users, teams, workflows, steps,                  workflows, workflowSteps, analytics
  executions, logs, outbox_events                  (+ best-effort execution lock)

 Execute API ──► [TX] execution(PENDING) + outbox row ──commit──► OutboxRelay ──► Kafka topic "workflow-execution"
                                                                                     │
                                                    WorkflowExecutionConsumer ◄──────┘  (consumer group)
                                                              │
                                              WorkflowExecutionProcessor  (claim PENDING→RUNNING)
                                                              │
                                    WorkflowEngine ──► StepExecutor per step type ──► execution_logs
                                                              │
                                                    execution COMPLETED / FAILED
```

Packages (`com.flowforge`): `config`, `controller`, `service` / `service.impl`, `repository`, `entity`,
`dto.request` / `dto.response`, `security`, `kafka`, `redis`, `exception`, `mapper`, `enums`, plus `engine`
(step execution engine and its `executors`).

## Prerequisites

- JDK 21+ (built with `--release 21`, also builds on newer JDKs) and Maven 3.9+
- Docker Desktop (for Redis and Kafka)
- A running SQL Server with an (empty) database called `FlowForge` and a SQL login that can create tables in it

## SQL Server setup

1. Make sure SQL Server accepts **TCP/IP** connections on port 1433 (SQL Server Configuration Manager → Protocols) and
   **SQL Server authentication** is enabled (mixed mode).
2. The database `FlowForge` must exist; the tables are created automatically by Hibernate (`ddl-auto: update`).
3. The login needs rights to create tables (e.g. `db_owner` on `FlowForge`).

The JDBC URL uses `encrypt=true;trustServerCertificate=true`, which works with the default self-signed certificate.

## Environment configuration

All settings are in `src/main/resources/application.yml`. Secrets come from environment variables.
For local work copy `.env.example` to `.env` (git-ignored) – the app reads `./.env` automatically when started from the project folder
(IntelliJ/VS Code: use the project folder as working directory). Real environment variables take precedence.

| Variable | Purpose | Default |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | SQL Server location | `MYSTILAP-447`, `1433`, `FlowForge` |
| `DB_USERNAME`, `DB_PASSWORD` | SQL login | **required** |
| `JWT_SECRET` | HS256 signing key, ≥ 32 chars | **required** |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | creates an ADMIN user at startup (skipped when empty) | empty |
| `REDIS_HOST`, `REDIS_PORT` | Redis | `localhost`, `6379` |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka | `localhost:9092` |

A `.env` for your local setup has already been created (git-ignored). Further tuning (TTLs, retries, topic partitions, delay limit…)
lives under the `flowforge:` section of `application.yml`.

## Start the infrastructure

```bash
docker compose up -d      # Redis :6379 and Kafka (KRaft, no Zookeeper) :9092, with health checks and volumes
docker compose ps         # both should become "healthy"
docker compose down       # stop (data is kept in volumes; add -v to wipe it)
```

Kafka advertises `localhost:9092` for clients on your machine (and `kafka:19092` for other containers).

## Build and run

```bash
mvn clean install         # compiles and runs all tests (tests need no SQL Server/Redis/Kafka)
mvn spring-boot:run       # starts on http://localhost:8080
```

Swagger UI: <http://localhost:8080/swagger-ui/index.html> · OpenAPI JSON: <http://localhost:8080/v3/api-docs> (both public)

## Authentication

- `POST /api/auth/register` – creates a `USER` (self-registration can never create an admin). Duplicate emails → 400.
- `POST /api/auth/login` – returns `accessToken` (JWT, 30 min), `refreshToken` (7 days).
- `POST /api/auth/refresh` – exchanges a refresh token for a new pair. Refresh tokens are random opaque strings, stored **hashed**
  (SHA-256) and **rotated**: each can be used once.
- `GET /api/auth/me` – current user.
- Stateless: every request carries `Authorization: Bearer <accessToken>`. Passwords are BCrypt hashed and never returned.
- In Swagger: log in, copy `accessToken`, click **Authorize**, paste the token (without `Bearer`).
- Roles: `ADMIN` (global, sees everything, can list users/change roles) and `USER`. The first admin comes from `ADMIN_EMAIL`/`ADMIN_PASSWORD`.

### Authorization rules

| Resource | Rule |
|---|---|
| Team, its members, workflows, steps, executions, logs | team members only (global ADMIN: everything). Others get **403** |
| Update team, add/remove members | team `OWNER` or `ADMIN` |
| Delete team | owner (team must have no workflows) |
| Create/edit workflows & steps, execute, retry | any team member |
| Delete workflow | its creator, or team `OWNER`/`ADMIN` |
| `GET /api/users` | global ADMIN. Other user endpoints: yourself or ADMIN |

## Quick walkthrough (Swagger or curl)

1. `POST /api/auth/register`, then `POST /api/auth/login` → Authorize.
2. `POST /api/teams` `{"name":"My team"}` → team id. `POST /api/teams/{id}/members` `{"userId":2}` to add people.
3. `POST /api/workflows` `{"name":"Demo","teamId":1}` (created as `DRAFT`).
4. Add steps (`POST /api/workflows/{id}/steps`), for example:
   ```json
   {"stepName":"Start","stepType":"TRIGGER","configuration":{}}
   {"stepName":"Fetch","stepType":"HTTP_REQUEST","configuration":{"method":"GET","url":"https://jsonplaceholder.typicode.com/todos/1"}}
   {"stepName":"Check","stepType":"CONDITION","configuration":{"left":"{{steps.Fetch.statusCode}}","operator":"EQUALS","right":"200","onFalse":"FAIL"}}
   {"stepName":"Log","stepType":"ACTION","configuration":{"action":"LOG","message":"todo {{steps.Fetch.body.id}} fetched"}}
   ```
5. `PATCH /api/workflows/{id}/status` `{"status":"ACTIVE"}`.
6. `POST /api/workflows/{id}/execute` (optional body `{"payload":{"name":"Ada"}}`) → **202** with a `PENDING` execution.
7. `GET /api/executions/{executionId}` until `COMPLETED`/`FAILED`; `GET /api/executions/{executionId}/logs` for per-step input/output/errors.
8. To test failure + retry add an `ACTION` step `{"action":"FAIL","message":"boom"}`, execute, then `POST /api/executions/{id}/retry`.
9. `GET /api/analytics/overview|workflows|executions|failures`.

All list endpoints accept `page`, `size` (max 100) and `sort` (e.g. `?sort=name,asc`). Every success response has the shape
`{"success":true,"message":"…","data":…,"timestamp":"…"}`; errors are `{"timestamp","status","error","message","path"}` (plus `errors` for validation).

## Step types and configuration

Strings in any config can use `{{placeholders}}`: `{{trigger.<key>}}` (execute payload), `{{steps.<stepName>.<field>}}` or
`{{steps.<stepOrder>.<field>}}` (output of an earlier step), `{{vars.<name>}}` (set by `ACTION SET_VARIABLE`),
`{{workflow.id}}`, `{{execution.id}}`. A string that is exactly one placeholder keeps its type; unknown paths become `""`.
Sensitive keys (authorization, token, secret, password, api-key, cookie) are masked as `***` in stored logs.

| Type | Configuration | Output |
|---|---|---|
| `TRIGGER` | `{"triggerType":"MANUAL"}` (optional). At most one per workflow, always the first step. | `triggerType`, `payload`, `triggeredAt` |
| `HTTP_REQUEST` | `method` (GET/POST/PUT/PATCH/DELETE, default GET), `url` (required), `headers` (object), `body` (object/array → JSON, or string), `timeoutSeconds` (1-300), `expectedStatus` (list; default any 2xx) | `statusCode`, `headers`, `body` |
| `CONDITION` | `left`, `operator`, `right`, `onFalse`. Operators: `EQUALS NOT_EQUALS GREATER_THAN GREATER_THAN_OR_EQUAL LESS_THAN LESS_THAN_OR_EQUAL CONTAINS STARTS_WITH ENDS_WITH MATCHES IS_EMPTY IS_NOT_EMPTY`. `onFalse`: `STOP` (default: finish successfully, remaining steps `SKIPPED`) or `FAIL`. | `result`, … |
| `DELAY` | `duration`, `unit` (`MILLISECONDS`/`SECONDS`/`MINUTES`, default SECONDS). Max 60 s (`flowforge.execution.max-delay-seconds`). | `delayedMs` |
| `ACTION` | `{"action":"LOG","message":"…","level":"INFO"}`, `{"action":"SET_VARIABLE","name":"x","value":"…"}`, `{"action":"FAIL","message":"…"}` | depends on action |

`HTTP_REQUEST` does not follow redirects and **blocks localhost/private-network targets** (SSRF protection); set
`flowforge.execution.http.allow-private-addresses: true` to call internal services.
Configurations are validated when a step is created/updated (400 on error).

To add an integration: implement `StepExecutor` as a Spring `@Component` and add the value to `StepType`; the registry picks it up.

## Kafka event flow

1. `POST /api/workflows/{id}/execute` validates that the workflow exists, belongs to a team you are in, is `ACTIVE` and has steps.
2. In **one DB transaction** it inserts the `WorkflowExecution` (`PENDING`) and an `outbox_events` row containing the JSON event.
3. **After commit**, `OutboxRelay` publishes the event to topic `workflow-execution` (key = execution id, JSON value
   `WorkflowExecutionEvent{eventId, executionId, workflowId, triggeredBy, attempt, occurredAt}`) and marks the outbox row `SENT`.
   If Kafka is down or the app crashes, a scheduler re-sends rows that are still `PENDING` – an event is never lost and never
   published for a rolled-back transaction (transactional outbox, at-least-once delivery).
4. `WorkflowExecutionConsumer` (`@KafkaListener`, consumer group `flowforge-workflow-executors`, 3 partitions, concurrency 3) receives it.
   Run several app instances and the group splits the partitions between them.
5. `WorkflowExecutionProcessor` **claims** the execution with an atomic `UPDATE … SET status='RUNNING' WHERE status='PENDING' AND retryCount=:attempt`.
   Duplicate, redelivered or stale events claim nothing and are ignored (idempotent). A Redis lock adds a cheap extra guard (fails open if Redis is down).
6. It loads the workflow and its steps **from SQL Server** (never from the cache, so edits are always honoured) and runs the steps in order.
   Each step writes an `execution_logs` row (`RUNNING → SUCCESS/FAILED`; steps after a failure are `SKIPPED`).
7. The execution becomes `COMPLETED`, or `FAILED` with `errorMessage` as soon as one step fails. A crashed run can never end as successful, and a
   scheduler fails executions stuck in `RUNNING` for more than 30 minutes.
8. **Retry**: `POST /api/executions/{id}/retry` (only `FAILED`, max 3 retries, workflow must be `ACTIVE`) atomically moves it back to `PENDING`,
   increments `retryCount` and queues a new event with the new `attempt`; old logs are kept (each log has its `attempt`).
9. Consumer errors (e.g. database temporarily unavailable): 3 retries 2 s apart, then the record goes to the dead letter topic `workflow-execution.DLT`.
   Malformed messages go to the DLT directly.

Watch it live:
```bash
docker exec flowforge-kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic workflow-execution --from-beginning
```
(from Git Bash prefix the command with `MSYS_NO_PATHCONV=1`). The app log shows `Published event…`, `Received event…`, `Execution N finished: COMPLETED`.

## Redis caching

| Cache | Content | TTL | Annotations |
|---|---|---|---|
| `workflows` | workflow details by id | 10 min | `@Cacheable` (read), `@CachePut` (update, status change, create), `@CacheEvict` (delete) |
| `workflowSteps` | ordered steps by workflow id | 10 min | `@Cacheable` (read), `@CacheEvict` on add/update/delete/reorder/workflow delete |
| `analytics` | overview, per-workflow, daily series | 60 s | `@Cacheable`, cleared whenever an execution is created/finishes or workflows change |

- Authorization is checked on every request, never cached.
- The cache advice wraps the transaction (`@EnableCaching(order=…)`), so evictions/puts happen **after commit**.
- Redis down → `CacheErrorHandler` logs a warning and the request is served from SQL Server; the execution engine never reads the cache.
- Inspect: `docker exec flowforge-redis redis-cli --scan --pattern "flowforge:*"` and `redis-cli ttl flowforge:workflows:1`.
  Call `GET /api/workflows/{id}` twice (the second call is served from Redis), update the workflow and see the key refreshed.

## Database

Hibernate creates: `users`, `refresh_tokens`, `teams`, `team_members`, `workflows`, `workflow_steps`, `workflow_executions`,
`execution_logs`, `outbox_events` with foreign keys, unique constraints (user email, team+user) and indexes.

Relationships: User 1–* Team (owner) · Team *–* User via TeamMember · Team 1–* Workflow · Workflow 1–* WorkflowStep ·
Workflow 1–* WorkflowExecution · WorkflowExecution 1–* ExecutionLog. All associations are `LAZY`; list queries use entity graphs.

## Tests

`mvn test` runs unit tests (Mockito) and Spring Boot integration tests on in-memory H2 – **no SQL Server, Redis or Docker needed**.
`EmbeddedKafkaFlowTest` starts an in-JVM Kafka broker and verifies the real producer → topic → consumer → engine round trip.
