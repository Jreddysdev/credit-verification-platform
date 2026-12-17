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
@EmbeddedKafka(partitions = 3, topics = {"verification.completed.v1", "verification.completed.v1.DLT"},
    bootstrapServersProperty = "spring.kafka.bootstrap-servers")
class VerificationKafkaIT {
    @Autowired VerificationStore store;
    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired ObjectMapper mapper;
    @Autowired org.springframework.kafka.test.EmbeddedKafkaBroker broker;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    VerificationEventConsumer auditConsumer;

    @Test void publishesAndConsumesOutboxEvent() {
        String reference = "DEMO-K" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        store.save(new VerificationApplication.Request(reference, true));
        await().atMost(Duration.ofSeconds(45)).untilAsserted(() -> {
            assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM verification_outbox WHERE reference = ? AND published_at IS NOT NULL",
                Integer.class, reference));
            assertEquals(java.util.List.of("DOCUMENT_PRESENT"), jdbc.queryForList(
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

    @Test void malformedEventGoesToDeadLetterAndPartitionContinues() throws Exception {
        var props = org.springframework.kafka.test.utils.KafkaTestUtils.consumerProps(
            "dlt-test-" + UUID.randomUUID(), "false", broker);
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
            org.apache.kafka.common.serialization.StringDeserializer.class);
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
            org.apache.kafka.common.serialization.StringDeserializer.class);
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new org.apache.kafka.clients.consumer.KafkaConsumer<String, String>(props)) {
            consumer.subscribe(java.util.List.of("verification.completed.v1.DLT"));
            String key = "poison-" + UUID.randomUUID();
            String bad = "{invalid-json";
            UUID marker = UUID.randomUUID();
            kafka.send("verification.completed.v1", key, bad).get(10, TimeUnit.SECONDS);
            kafka.send("verification.completed.v1", key,
                mapper.writeValueAsString(new OutboxPublisher.Event(marker, "DEMO-RECOVERY", "DOCUMENT_PRESENT")))
                .get(10, TimeUnit.SECONDS);
            await().pollInSameThread().atMost(Duration.ofSeconds(45)).until(() -> {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key()) && bad.equals(record.value())) return true;
                }
                return false;
            });
            await().atMost(Duration.ofSeconds(45)).untilAsserted(() ->
                assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM processed_verification_events WHERE event_id = ?", Integer.class, marker)));
        }
    }

    @Test void transientFailureRetriesAndRecovers() throws Exception {
        UUID id = UUID.randomUUID();
        String payload = mapper.writeValueAsString(new OutboxPublisher.Event(id, "DEMO-RETRY01", "DOCUMENT_PRESENT"));
        org.mockito.Mockito.doThrow(new org.springframework.dao.TransientDataAccessResourceException("Simulated temporary outage"))
            .doCallRealMethod().when(auditConsumer).consume(payload);
        kafka.send("verification.completed.v1", "DEMO-RETRY01", payload).get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(45)).untilAsserted(() -> {
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM processed_verification_events WHERE event_id = ?", Integer.class, id));
            org.mockito.Mockito.verify(auditConsumer, org.mockito.Mockito.times(2)).consume(payload);
        });
    }
}
