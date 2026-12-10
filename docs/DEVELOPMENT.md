# Development notes

## Search and delivery requirements

Codex generated the initial API, worker and tests from the [implementation brief](PROMPTS.md). Two acceptance scenarios drove the design of the job queue and result storage.

> Submit a valid query with the worker paused.

> Deliver the same job event twice and restart a consumer.

The API returns HTTP 202 and a job ID before the worker processes the search. The worker records the processed job ID so a repeated message does not add a second result. In the fixture run, four input records yielded three publications after deduplication. [Service acceptance tests](../acceptance.py)

## Worker change

The baseline RabbitMQ listener also built success and failure reports. Moving that decision into `ReportGenerator` made it possible to test an upstream error without starting RabbitMQ. The regression test checks the failed status, error message and original job ID. [Regression test](../src/test/java/edu/cs5800/researchpulse/ReportGeneratorTest.java)
