# ResearchPulse design
A researcher submits a topic and can leave while a worker retrieves publication metadata. The API accepts searches independently of the worker. Durable broker queues preserve outstanding work. Process boundaries allow each service to restart with its own H2 database.

| Use case | User action or fault | Required outcome |
|---|---|---|
| Submit | POST a valid topic while the worker is stopped | Return 202 and a job ID. Persist the job and pending request together. |
| Analyze | Start the worker | Fetch up to 25 works from one provider page, deduplicate by work ID, rank and summarize the returned subset. |
| Track | GET the same job ID | Return QUEUED, COMPLETED or FAILED. On success include source, ranked list and counts by year. |
| Recover | Redeliver an earlier request or restart a service | Keep a single recorded result. Do not inflate counts. |
| Reject or fail | Submit a blank topic, or lose the upstream connection | Return 400 for invalid input. A valid job can finish FAILED with a retrievable reason after bounded retries. |

## Analysis class diagram
```mermaid
classDiagram
    AnalyticsWorker --> ReportGenerator
    ReportGenerator --> AnalysisWorkflow
    TrendReport --|> AnalysisWorkflow
    DiscoveryReport --|> AnalysisWorkflow
    AnalysisWorkflow --> PublicationSource
    RetryingPublicationSource ..|> PublicationSource
    RetryingPublicationSource --> PublicationSource
    OpenAlexAdapter ..|> PublicationSource
    AnalysisWorkflow --> PublicationRanking
    CitationRanking ..|> PublicationRanking
    RecentFirst ..|> PublicationRanking
```

## Message ownership
The REST controller hands validated input to ResearchFacade. In one local transaction, the facade saves a queued job and an outbox row. The publisher sends a persistent message and removes the row after a successful broker acknowledgement and routing. The worker checks its processed job table before fetching. ReportGenerator turns the completed analysis or provider failure into a terminal result with the original job ID. A second outbox delivers that result to the API. A conditional update changes the client-facing record once.

The sequence diagram, run instructions, fixture expectations, and the exact pattern locations appear in the README. Sample and live results are scoped to the works returned by one OpenAlex query page. Rankings and year counts do not represent the complete research literature.
