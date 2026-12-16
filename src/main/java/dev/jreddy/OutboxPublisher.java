package dev.jreddy;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name="verification.events.enabled", havingValue="true")
public class OutboxPublisher {
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;

    public OutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.mapper = mapper;
    }

    @Scheduled(fixedDelayString="${verification.events.poll-ms:2000}")
    @Transactional(rollbackFor=Exception.class)
    public void publish() throws Exception {
        var events = jdbc.query("""
            SELECT event_id, reference, status FROM verification_outbox
            WHERE published_at IS NULL ORDER BY created_at LIMIT 10 FOR UPDATE SKIP LOCKED
            """, (rs, row) -> new Event(rs.getObject("event_id", UUID.class),
                rs.getString("reference"), rs.getString("status")));
        for (var event : events) {
            kafka.send("verification.completed.v1", event.reference(), mapper.writeValueAsString(event))
                .get(10, TimeUnit.SECONDS);
            jdbc.update("UPDATE verification_outbox SET published_at = CURRENT_TIMESTAMP WHERE event_id = ?", event.eventId());
        }
    }

    public record Event(UUID eventId, String reference, String status) {}
}
