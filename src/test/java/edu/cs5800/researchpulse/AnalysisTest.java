package edu.cs5800.researchpulse;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisTest {
    private List<Publication> sample() throws Exception {
        var raw = new ClassPathResource("openalex-fixture.json").getContentAsString(StandardCharsets.UTF_8);
        return OpenAlexAdapter.map(new ObjectMapper(),raw);
    }
    @Test void blankTopicBackwardsYearsAndInvalidLimitAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new WorkSearch.Builder("  ").build());
        assertThrows(IllegalArgumentException.class, () -> new WorkSearch.Builder("x").years(2024,2020).build());
        assertThrows(IllegalArgumentException.class, () -> new WorkSearch.Builder("x").limit(26).build());
    }
    @Test void adapterRetainsUnknownYearAndIgnoresMissingId() throws Exception {
        assertEquals(4, sample().size());
        assertNull(sample().get(2).year());
        assertTrue(OpenAlexAdapter.map(new ObjectMapper(), "{\"results\":[{\"display_name\":\"Missing ID\"}]}").isEmpty());
        assertThrows(SourceFailure.class, () -> OpenAlexAdapter.map(new ObjectMapper(), "{}"));
    }
    @Test void duplicateAndTiedCitationsHaveDeterministicOutput() throws Exception {
        var q = new WorkSearch.Builder("graph coloring").build();
        var publications = sample();
        var analysis = new TrendReport().run(q, ignored -> publications);
        assertEquals(List.of("fixture:W01","fixture:W02","fixture:W03"), analysis.publications().stream().map(Publication::id).toList());
        assertEquals(3L, analysis.years().values().stream().mapToLong(v -> v).sum());
        assertEquals(1L, analysis.years().get("unknown"));
    }
    @Test void recentRankingAndYearWindowWorkOnSameSource() throws Exception {
        var q = new WorkSearch.Builder("graph coloring").years(2023,2025).rank(WorkSearch.Rank.RECENT)
                .report(WorkSearch.Report.DISCOVERY).build();
        var publications = sample();
        var result = AnalysisWorkflow.forReport(q.report()).run(q, ignored -> publications);
        assertEquals(1, result.publications().size());
        assertEquals(2024, result.publications().get(0).year());
        assertTrue(result.summary().contains("A coloring heuristic"));
    }
    @Test void retriesRecoverableErrorsOnly() throws Exception {
        AtomicInteger tries = new AtomicInteger();
        var q = new WorkSearch.Builder("graph coloring").build();
        var transientSource = new RetryingPublicationSource(ignored -> {
            if (tries.incrementAndGet() == 1) throw new SourceFailure("Busy", true);
            return List.of();
        },0);
        assertTrue(transientSource.fetch(q).isEmpty());
        assertEquals(2,tries.get());
        tries.set(0);
        var permanent = new RetryingPublicationSource(ignored -> {
            tries.incrementAndGet(); throw new SourceFailure("Invalid", false);
        },0);
        assertThrows(SourceFailure.class, () -> permanent.fetch(q));
        assertEquals(1,tries.get());
    }
    @Test void upstreamOutageStopsAfterThreeAttempts() {
        var q = new WorkSearch.Builder("graph coloring").build();
        AtomicInteger tries = new AtomicInteger();
        var source = new RetryingPublicationSource(ignored -> {
            tries.incrementAndGet(); throw new SourceFailure("Timed out", true);
        },0);
        assertThrows(SourceFailure.class, () -> source.fetch(q));
        assertEquals(3,tries.get());
    }
}
