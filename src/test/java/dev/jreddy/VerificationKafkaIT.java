package dev.jreddy;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "verification.events.enabled=true",
    "verification.events.poll-ms=200",
    "spring.kafka.consumer.auto-offset-reset=earliest"
})
@EmbeddedKafka(partitions = 3, topics = "verification.completed.v1",
    bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class VerificationKafkaIT {
    @Autowired VerificationStore store;
    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired ObjectMapper mapper;

    @Test void publishesAndConsumesOutboxEvent() {
        String reference = "DEMO-K" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        store.save(new VerificationApplication.Request(reference, true));
        await().atMost(Duration.ofSeconds(45)).untilAsserted(() -> {
            assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM verification_outbox WHERE reference = ? AND published_at IS NOT NULL",
                Integer.class, reference));
            assertEquals("DOCUMENT_PRESENT", jdbc.queryForObject(
                "SELECT status FROM processed_verification_events WHERE reference = ?",
                String.class, reference));
        });
    }

    @Test void duplicateMessagesCreateOneAuditRecord() throws Exception {
        UUID id = UUID.randomUUID();
        String reference = "DEMO-D" + id.toString().replace("-", "").substring(0, 12).toUpperCase();
        String payload = mapper.writeValueAsString(new OutboxPublisher.Event(id, reference, "REVIEW_REQUIRED"));
        kafka.send("verification.completed.v1", reference, payload).get(10, TimeUnit.SECONDS);
        kafka.send("verification.completed.v1", reference, payload).get(10, TimeUnit.SECONDS);
        // A following marker on the same partition proves the listener progressed past both duplicates.
        UUID marker = UUID.randomUUID();
        kafka.send("verification.completed.v1", reference,
            mapper.writeValueAsString(new OutboxPublisher.Event(marker, reference, "REVIEW_REQUIRED")))
            .get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(45)).untilAsserted(() -> {
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM processed_verification_events WHERE event_id = ?", Integer.class, marker));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM processed_verification_events WHERE event_id = ?", Integer.class, id));
        });
    }
}
