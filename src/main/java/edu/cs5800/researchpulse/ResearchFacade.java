package edu.cs5800.researchpulse;

import java.util.UUID;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("api")
public class ResearchFacade {
    private final JdbcTemplate db;
    private final EventCodec codec;
    private final Outbox outbox;
    ResearchFacade(JdbcTemplate db, EventCodec codec, Outbox outbox) { this.db = db; this.codec = codec; this.outbox = outbox; }
    @Transactional
    public UUID submit(WorkSearch search) {
        var id = UUID.randomUUID();
        var queued = new Messaging.Result(id, "QUEUED", null, null, null);
        db.update("insert into jobs(id,status,body,query_json) values(?,?,?,?)", id, queued.status(), codec.write(queued), codec.write(search));
        outbox.add(id, Messaging.REQUESTS, codec.write(new Messaging.Request(id, search)));
        return id;
    }
    Messaging.Result get(UUID id) {
        return db.query("select body from jobs where id=?", (rs,n) -> codec.read(rs.getString(1), Messaging.Result.class), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown job"));
    }
    @RabbitListener(queues = Messaging.RESULTS)
    @Transactional
    public void accept(String body) {
        var event = codec.read(body, Messaging.Result.class);
        db.update("update jobs set status=?, body=? where id=? and status='QUEUED'", event.status(), body, event.id());
    }
}
