package edu.cs5800.researchpulse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("worker")
class ReportGenerator {
    private final PublicationSource source;
    private final String mode;

    ReportGenerator(PublicationSource source, @Value("${research.source}") String mode) {
        this.source = source;
        this.mode = mode;
    }

    Messaging.Result generate(Messaging.Request request) {
        try {
            var search = request.search();
            var analysis = AnalysisWorkflow.forReport(search.report()).run(search, source);
            return new Messaging.Result(request.id(), "COMPLETED", mode, analysis, null);
        } catch (SourceFailure failure) {
            return new Messaging.Result(request.id(), "FAILED", mode, null, failure.getMessage());
        }
    }
}
