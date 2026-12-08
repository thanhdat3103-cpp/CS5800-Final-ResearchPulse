package edu.cs5800.researchpulse;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReportGeneratorTest {
    @Test void providerFailureBecomesTerminalResultForOriginalJob() {
        var job = new Messaging.Request(UUID.randomUUID(), new WorkSearch.Builder("graph coloring").build());
        var reports = new ReportGenerator(q -> { throw new SourceFailure("Unavailable", true); }, "live");
        var result = reports.generate(job);
        assertEquals(job.id(), result.id());
        assertEquals("FAILED", result.status());
        assertEquals("Unavailable", result.error());
        assertNull(result.analysis());
    }
}
