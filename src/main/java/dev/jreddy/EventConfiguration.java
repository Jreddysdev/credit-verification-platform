package dev.jreddy;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name="verification.events.enabled", havingValue="true")
class EventConfiguration {
    @Bean NewTopic verificationTopic() {
        return TopicBuilder.name("verification.completed.v1").partitions(3).replicas(1).build();
    }
}
