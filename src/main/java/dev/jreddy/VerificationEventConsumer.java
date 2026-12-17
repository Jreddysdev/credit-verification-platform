package dev.jreddy;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "verification.events.enabled", havingValue = "true")
public class VerificationEventConsumer {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public VerificationEventConsumer(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @KafkaListener(topics = "verification.completed.v1", groupId = "verification-audit-v1")
    @Transactional(rollbackFor = Exception.class)
    public void consume(String payload) throws Exception {
        var event = mapper.readValue(payload, OutboxPublisher.Event.class);
        if (event.eventId() == null || event.reference() == null ||
            !event.reference().matches("DEMO-[A-Z0-9]{4,20}") ||
            !("DOCUMENT_PRESENT".equals(event.status()) || "REVIEW_REQUIRED".equals(event.status()))) {
            throw new IllegalArgumentException("Invalid verification event");
        }
        jdbc.update("""
            INSERT INTO processed_verification_events(event_id, reference, status)
            VALUES (?, ?, ?) ON CONFLICT (event_id) DO NOTHING
            """, event.eventId(), event.reference(), event.status());
    }
}
