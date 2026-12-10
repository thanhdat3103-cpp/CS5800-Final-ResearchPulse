# Development record

The project selection criteria covered feasibility, use cases, architecture and seven design patterns.

The design brief specified two independent local applications, seven patterns in each, and acceptance tests for both.

An LLM generated the Java implementation and its tests. The initial source is preserved at the local-baseline tag. The local-refactor tag identifies the first change in responsibility. The repository README names the affected classes and explains the benefit. The implementation was exercised through HTTP and the browser as well as domain tests. The two applications have independent builds and data stores.

A single build supplies two profiles that run in separate JVMs. A deterministic sample covers duplicates, unknown years and ranking ties. The live integration uses RabbitMQ and an actual public OpenAlex query. The source mode appears in each terminal result.
