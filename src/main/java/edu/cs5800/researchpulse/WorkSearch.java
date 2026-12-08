package edu.cs5800.researchpulse;

import java.util.Locale;

public record WorkSearch(String topic, Integer fromYear, Integer toYear, int limit, Rank rank, Report report) {
    public enum Rank { CITATIONS, RECENT }
    public enum Report { TREND, DISCOVERY }

    public static class Builder {
        private final String topic;
        private Integer from, to, limit;
        private Rank rank;
        private Report report;
        public Builder(String topic) { this.topic = topic; }
        public Builder years(Integer from, Integer to) { this.from = from; this.to = to; return this; }
        public Builder limit(Integer n) { limit = n; return this; }
        public Builder rank(Rank value) { rank = value; return this; }
        public Builder report(Report value) { report = value; return this; }
        public WorkSearch build() {
            var q = new WorkSearch(topic == null ? "" : topic.strip(), from, to, limit == null ? 10 : limit,
                    rank == null ? Rank.CITATIONS : rank, report == null ? Report.TREND : report);
            RequestRule.first().check(q);
            return q;
        }
    }
}

abstract class RequestRule {
    private final RequestRule next;
    RequestRule(RequestRule next) { this.next = next; }
    static RequestRule first() { return new TopicRule(new YearRule(new LimitRule())); }
    final void check(WorkSearch q) { validate(q); if (next != null) next.check(q); }
    abstract void validate(WorkSearch q);
}
final class TopicRule extends RequestRule {
    TopicRule(RequestRule next) { super(next); }
    void validate(WorkSearch q) {
        if (q.topic().isBlank() || q.topic().length() > 160) throw new IllegalArgumentException("Topic must contain 1 to 160 characters.");
    }
}
final class YearRule extends RequestRule {
    YearRule(RequestRule next) { super(next); }
    void validate(WorkSearch q) {
        Integer from = q.fromYear(), to = q.toYear();
        if ((from != null && (from < 1000 || from > 9999)) || (to != null && (to < 1000 || to > 9999))
                || (from != null && to != null && from > to)) throw new IllegalArgumentException("Invalid publication year range.");
    }
}
final class LimitRule extends RequestRule {
    LimitRule() { super(null); }
    void validate(WorkSearch q) {
        if (q.limit() < 1 || q.limit() > 25) throw new IllegalArgumentException("Limit must be between 1 and 25.");
    }
}
