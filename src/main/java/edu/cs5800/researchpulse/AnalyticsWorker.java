package edu.cs5800.researchpulse;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.slf4j.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Configuration
@Profile("worker")
class Sources {
    @Bean PublicationSource publications(ObjectMapper json, @Value("${research.source}") String mode,
                                        @Value("${openalex.key:}") String key) throws IOException {
        PublicationSource source = switch (mode) {
            case "live" -> new OpenAlexAdapter(json, key);
            case "fixture" -> {
                String body = new ClassPathResource("openalex-fixture.json").getContentAsString(StandardCharsets.UTF_8);
                yield q -> OpenAlexAdapter.map(json, body);
            }
            default -> throw new IllegalArgumentException("Use fixture or live for research.source");
        };
        return new RetryingPublicationSource(source, 350);
    }
}

@Service
@Profile("worker")
public class AnalyticsWorker {
    private static final Logger log = LoggerFactory.getLogger(AnalyticsWorker.class);
    private final JdbcTemplate db;
    private final EventCodec codec;
    private final Outbox outbox;
    private final PublicationSource source;
    private final String mode;

    AnalyticsWorker(JdbcTemplate db, EventCodec codec, Outbox outbox, PublicationSource source,
                    @Value("${research.source}") String mode) {
        this.db = db; this.codec = codec; this.outbox = outbox; this.source = source; this.mode = mode;
    }

    @RabbitListener(queues = Messaging.REQUESTS)
    @Transactional
    public void process(String body) {
        var request = codec.read(body, Messaging.Request.class);
        var exists = db.queryForObject("select count(*) from processed_jobs where id=?", Integer.class, request.id());
        if (Objects.requireNonNull(exists) != 0) return;
        Messaging.Result result;
        try {
            var analysis = AnalysisWorkflow.forReport(request.search().report()).run(request.search(), source);
            result = new Messaging.Result(request.id(), "COMPLETED", mode, analysis, null);
        } catch (SourceFailure e) {
            result = new Messaging.Result(request.id(), "FAILED", mode, null, e.getMessage());
        }
        var payload = codec.write(result);
        db.update("insert into processed_jobs(id,body) values(?,?)", request.id(), payload);
        outbox.add(request.id(), Messaging.RESULTS, payload);
        log.info("Job {} source={} status={}", request.id(), mode, result.status());
    }
}
