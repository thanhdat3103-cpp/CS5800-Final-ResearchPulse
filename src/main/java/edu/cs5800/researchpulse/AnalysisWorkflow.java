package edu.cs5800.researchpulse;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

record Publication(String id, String title, Integer year, int citations) {}
record Analysis(List<Publication> publications, Map<String,Long> years, String summary) {}

interface PublicationRanking {
    Comparator<Publication> order();
}
final class CitationRanking implements PublicationRanking {
    public Comparator<Publication> order() {
        return Comparator.comparingInt(Publication::citations).reversed().thenComparing(Publication::id);
    }
}
final class RecentFirst implements PublicationRanking {
    public Comparator<Publication> order() {
        return Comparator.comparing(Publication::year, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Publication::id);
    }
}

abstract class AnalysisWorkflow {
    final Analysis run(WorkSearch q, PublicationSource source) throws SourceFailure {
        var distinct = new LinkedHashMap<String,Publication>();
        for (Publication p : source.fetch(q)) {
            if (q.fromYear() != null && (p.year() == null || p.year() < q.fromYear())) continue;
            if (q.toYear() != null && (p.year() == null || p.year() > q.toYear())) continue;
            distinct.putIfAbsent(p.id(), p);
        }
        PublicationRanking ranking = q.rank() == WorkSearch.Rank.RECENT ? new RecentFirst() : new CitationRanking();
        var works = distinct.values().stream().sorted(ranking.order()).limit(q.limit()).toList();
        var years = works.stream().collect(Collectors.groupingBy(p -> p.year() == null ? "unknown" : p.year().toString(),
                TreeMap::new, Collectors.counting()));
        return new Analysis(works, years, summarize(works, years));
    }
    abstract String summarize(List<Publication> works, Map<String,Long> years);
    static AnalysisWorkflow forReport(WorkSearch.Report report) {
        return report == WorkSearch.Report.TREND ? new TrendReport() : new DiscoveryReport();
    }
}
final class TrendReport extends AnalysisWorkflow {
    String summarize(List<Publication> works, Map<String,Long> years) {
        return works.size() + " works across " + years.keySet().stream().filter(k -> !k.equals("unknown")).count() + " known publication years.";
    }
}
final class DiscoveryReport extends AnalysisWorkflow {
    String summarize(List<Publication> works, Map<String,Long> years) {
        return works.isEmpty() ? "No matching works." : "First in this ranking: " + works.get(0).title();
    }
}
