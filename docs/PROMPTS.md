# ResearchPulse implementation instructions

The following project-specific instructions are reproduced from the December 8 design brief used for generation. The proposed names and diagrams below describe the starting design. See [the implemented design](DESIGN.md) for the resulting classes and [the development notes](DEVELOPMENT.md) for the refactor.

## Application brief

**User and goal.** A researcher submits a scientific literature topic, follows a background analysis and reads a ranked list of publications plus a publication-year histogram. Demo queries such as “graph coloring” keep this application independent of RadLearn. It shares no code, cases or database with Part 1.

**Proposed stack.** Java 17 and Maven, a Spring Boot Research API, a separate Spring Boot analytics worker, RabbitMQ, and separate H2 files. Docker Compose starts the services for the demo. The public data source is OpenAlex Works. A small single-page query keeps the demo within casual API usage. [OpenAlex API reference](https://help.openalex.org/api/) and [authentication](https://help.openalex.org/api/authentication/).

| Component | Owns | Interface |
|---|---|---|
| Research API | Submitted query, job status, publication result for the client and pending outbound requests | POST /api/searches returns 202 and a job ID. GET /api/searches/{id} returns status and, on success, the result. |
| Analytics worker | Processed job/event records, normalized work IDs, computed rankings and pending result events | Consumes SearchRequested, calls OpenAlex and publishes SearchCompleted or SearchFailed. |
| RabbitMQ | Durable work and result queues | Carries job IDs and immutable event payloads between the two services. |
| OpenAlex | Source publication metadata | HTTPS GET /works with search, a bounded result size and the fields needed for the demonstration. |

### UML sequence view

```mermaid
sequenceDiagram
    participant C as Client
    participant A as Research API
    participant B as RabbitMQ
    participant W as Analytics worker
    participant O as OpenAlex
    C->>A: POST /api/searches
    A->>A: Store job and pending request
    A-->>C: 202 and job ID
    A->>B: SearchRequested
    B->>W: Deliver job
    W->>O: GET /works
    O-->>W: Publication metadata
    W->>W: Deduplicate, rank and aggregate
    W->>B: SearchCompleted or SearchFailed
    B->>A: Deliver result
    A->>A: Persist terminal status and result
    C->>A: GET /api/searches/{id}
    A-->>C: Status and result
```

**Reliability decisions.** Each service saves its domain change and pending outgoing event in one local transaction. A publisher marks an event sent after a broker confirmation. Consumers record the job/event identity and their local result before acknowledging delivery. A redelivery can then be acknowledged without repeating the effect. Bound retries for upstream timeouts and throttling. Communicate a terminal failure through the same result queue and REST resource.

### Proposed pattern-to-code map

| Pattern | Proposed implementation | Observable reason |
|---|---|---|
| Builder | WorkSearch.Builder assembles a validated topic, year range, result limit and sorting mode. | Optional filters can be added without long positional parameter lists. |
| Adapter | OpenAlexAdapter maps provider IDs, titles, years and citation counts into Publication records. | The analytics code is insulated from provider-specific fields. |
| Decorator | RetryingPublicationSource wraps a PublicationSource. | Transient failures can be retried while validation errors return immediately. |
| Facade | ResearchFacade exposes submit and getResult to the REST controller. | Job persistence, status lookup and message scheduling stay behind two use cases. |
| Strategy | CitationRanking and RecentFirst implement PublicationRanking with a stable ID tie-break. | The same result set supports two explainable rankings. |
| Chain of Responsibility | TopicValidator, YearRangeValidator and LimitValidator pass valid requests to the next handler. | An invalid request returns a clear error before it creates a job. |
| Template Method | AnalysisWorkflow.run fixes fetch, deduplicate, rank and persist, with concrete summary hooks for trend and discovery reports. | Both reports share delivery and normalization behavior while returning distinct summaries. |

### Acceptance examples

| ID | Given / when | Expected observation |
|---|---|---|
| D1 | Submit a valid query with the worker paused. | REST returns 202 and a job ID. After the pending event is published, the durable request queue contains the job. Start the worker and poll the same ID until completion. |
| D2 | A deterministic OpenAlex fixture supplies three distinct works and a duplicate. | The API returns three distinct IDs. Counts across known/unknown years sum to three, and ties follow the documented order. |
| D3 | Deliver the same job event twice and restart a consumer. | One terminal result remains available. The histogram and list sizes stay unchanged. |
| D4 | Submit a blank topic, then simulate an upstream outage on a separate valid request. | The blank topic returns 400 and creates no job. The valid job reaches FAILED after bounded retries and the reason can be retrieved. |
| D5 | Run both services with actual RabbitMQ and OpenAlex. | Capture the POST response, correlated worker log, a returned OpenAlex work ID, and the terminal GET response. Record this live run separately from fixture tests. |

Unit targets include provider mapping with missing years, deterministic ranking ties, request validation, retry classification and duplicate-event handling.

## Shared refactoring instruction

> Preserve a runnable generated version of each app. Pick a specific design weakness after inspecting the code. For example, moving feedback policy from a controller into an answer workflow would be worth documenting if the initial version actually contains that branch. Link the before/after methods and rerun the same observable scenario. Record the change that actually took place.

## Implementation outcome

Validation is implemented by `TopicRule`, `YearRule` and `LimitRule`. The worker calculates the report and persists it through its listener. Following the baseline, report construction moved into `ReportGenerator`; [the regression test](../src/test/java/edu/cs5800/researchpulse/ReportGeneratorTest.java) exercises its failure path.
