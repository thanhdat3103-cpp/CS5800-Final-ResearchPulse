package edu.cs5800.researchpulse;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.*;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Configuration
class Messaging {
    static final String REQUESTS = "research.search.requested";
    static final String RESULTS = "research.search.results";
    @Bean Queue requests() { return new Queue(REQUESTS, true); }
    @Bean Queue results() { return new Queue(RESULTS, true); }

    record Request(UUID id, WorkSearch search) {}
    record Result(UUID id, String status, String source, Analysis analysis, String error) {}
}
@Component
class EventCodec {
    private final ObjectMapper json;
    EventCodec(ObjectMapper json) { this.json = json; }
    String write(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Could not encode event", e); }
    }
    <T> T read(String value, Class<T> type) {
        try { return json.readValue(value, type); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Invalid stored event", e); }
    }
}
@Component
class Outbox {
    private static final Logger log = LoggerFactory.getLogger(Outbox.class);
    private final JdbcTemplate db;
    private final RabbitTemplate broker;
    private record Item(UUID id, String route, String body) {}
    Outbox(JdbcTemplate db, RabbitTemplate broker) { this.db = db; this.broker = broker; }
    void add(UUID id, String route, String body) {
        db.update("insert into outbox(id,route,body) values(?,?,?)", id, route, body);
    }

    @Scheduled(fixedDelay = 500)
    void publish() {
        var pending = db.query("select id,route,body from outbox order by created_at,id limit 20",
                (rs, n) -> new Item(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)));
        for (var item : pending) {
            try {
                var correlation = new CorrelationData();
                broker.convertAndSend("", item.route(), item.body(), correlation);
                var confirmation = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirmation.isAck() || correlation.getReturned() != null) return;
                db.update("delete from outbox where id=?", item.id());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); return;
            } catch (Exception e) {
                log.warn("Pending event {} will be retried ({})", item.id(), e.getClass().getSimpleName());
                return;
            }
        }
    }
}
