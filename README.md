# ResearchPulse

CS 5800 Part 2. A researcher submits a literature topic, receives a job ID and reads a ranked list and a publication-year histogram when analysis finishes. The API and analytics worker are independent Spring Boot processes. RabbitMQ delivers durable messages between them. Each service has its own H2 file.

## Run locally with Docker Compose

Use Docker with Compose v2. From this directory run `docker compose up --build -d`. Open http://127.0.0.1:8081 and run a search. RabbitMQ management is available at http://127.0.0.1:15672 using the local demo account `research` and password `research-local`. Run `docker compose down` to stop the system and retain data. The first build downloads images and Maven dependencies.

The default fixture contains four fixed records, including one duplicate and one work with an unknown year. Every query uses the same sample in fixture mode. The UI labels the data source on completion. Switch the worker to OpenAlex in PowerShell:

```powershell
$env:PUBLICATION_MODE = "live"
docker compose up -d --force-recreate worker
```

If OpenAlex requests an API key for your network's quota, set `OPENALEX_API_KEY` in the local environment before recreating the worker. Switch `PUBLICATION_MODE` back to `fixture` to return to the sample. The live worker fetches one search-relevance page of up to 25 works, applies the chosen ranking to that page, and returns up to the requested limit. The histogram describes the returned works.

### Run directly with Java and RabbitMQ

With a local RabbitMQ instance on port 5672 and the default localhost credentials, run `mvn package` with JDK 17 and Maven 3.9. Start these commands in separate terminals in this directory. Keep each process in a consistent working directory across restarts.

```text
java -jar target/researchpulse-0.1.0.jar --spring.profiles.active=api
java -jar target/researchpulse-0.1.0.jar --spring.profiles.active=worker
```

Use the JAR under the enclosing download's `bin` directory to skip compilation. Set `PUBLICATION_MODE=live` in the worker terminal to use OpenAlex. Set `RABBIT_HOST`, `RABBIT_PORT`, `RABBIT_USER`, or `RABBIT_PASSWORD` to override the native connection settings. In IntelliJ, open pom.xml and create two launch configurations for the ResearchPulse main class with the two profile arguments above.

## REST and ownership

Submit with `POST /api/searches`. The JSON body accepts `topic`, `fromYear`, `toYear`, `limit` (1–25), `rank` (CITATIONS or RECENT) and `report` (TREND or DISCOVERY). Optional fields have defaults. The response includes a Location header and the job ID. Poll `GET /api/searches/{id}` for QUEUED, COMPLETED or FAILED. The client can close and reopen the job URL.

```powershell
$body = @{ topic = "graph coloring"; limit = 5 } | ConvertTo-Json
$job = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8081/api/searches -ContentType application/json -Body $body
Invoke-RestMethod "http://127.0.0.1:8081/api/searches/$($job.id)" | ConvertTo-Json -Depth 8
```

```mermaid
sequenceDiagram
    participant C as Client
    participant A as Research API
    participant B as RabbitMQ
    participant W as Worker
    participant O as OpenAlex
    C->>A: Submit search
    A->>A: Save job and request event
    A-->>C: 202 and job ID
    A->>B: Publish request
    B->>W: Deliver request
    W->>O: Search works in live mode
    O-->>W: Publication metadata
    W->>W: Save analysis and result event
    W->>B: Publish result
    B->>A: Deliver result
    C->>A: Poll job
    A-->>C: Status and analysis
```

The API owns input, client-facing job state and its outgoing events. The worker owns processed job IDs, results and its outgoing events. The broker holds work while a consumer is down. Both services commit their data and pending message in one local transaction. A scheduled publisher removes an outbox entry after a broker confirmation and successful routing. The worker deduplicates requests by job ID, and a conditional API update prevents a second terminal result. The local configuration uses one worker consumer.

## Design patterns

All Java paths below start at `src/main/java/edu/cs5800/researchpulse/`.

| Pattern | Code | Design decision |
|---|---|---|
| Builder | WorkSearch.Builder | Builds one validated request from required and optional values. |
| Adapter | OpenAlexAdapter | Converts provider JSON into Publication records, preserving unknown years. |
| Decorator | RetryingPublicationSource | Wraps a source with at most three attempts for transient failures. |
| Facade | ResearchFacade | Handles job creation, message scheduling and status lookup for the REST controller. |
| Strategy | PublicationRanking, CitationRanking, RecentFirst in AnalysisWorkflow.java | Supports two orderings, each with a stable ID tie-break. |
| Chain of Responsibility | RequestRule, TopicRule, YearRule, LimitRule in WorkSearch.java | Each handler validates one aspect and passes accepted requests to the next. |
| Template Method | AnalysisWorkflow.run() | Two reports share the fetch, filter, deduplication, ranking and aggregation steps, with separate summary hooks. |

## Tests, demonstrations and refactoring

- Run `mvn test` for request validation, adapter mapping, stable ranking, histogram totals, retry behavior and terminal error construction.
- With all services running, use `python acceptance.py --mode fixture` for HTTP validation and deterministic results. With the worker in live mode, use `python acceptance.py --mode live` to require genuine OpenAlex work IDs. Python 3.9+ is needed only for this script.
- To demonstrate queued work, run `docker compose stop worker`, submit a search, and look for the request in `research.search.requested` in RabbitMQ management. Run `docker compose start worker` and inspect the same job ID. A blank topic returns HTTP 400 before persistence.
- To demonstrate replay, use RabbitMQ management's **Get messages** with requeue enabled while the worker is stopped. Save the request body. Start the worker and wait for a result. Publish the same body to the request queue with content type `text/plain`. The same job retains its result after restarting the worker and API.
- At `local-baseline`, the RabbitMQ listener decided how source exceptions became terminal reports. The refactor extracts `ReportGenerator`, allowing the failure policy to be tested independently of RabbitMQ and JDBC. The listener retains duplicate detection and transactional writes. View the change with `git diff local-baseline local-refactor -- src/main`.

[OpenAlex API reference](https://help.openalex.org/api/) · [Authentication](https://help.openalex.org/api/authentication/)

## Development

The implementation and tests were generated with an LLM using the course assignment and project design brief.

## Project materials

[Requirements, use cases and UML](docs/DESIGN.md) and [AI-assisted development record](docs/DEVELOPMENT.md).
