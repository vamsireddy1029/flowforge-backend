package com.flowforge.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.flowforge.config.AppConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.Map;

@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
@Configuration
public class KafkaProducerConfig {

    private Map<String, Object> baseProps(KafkaProperties kafkaProperties) {
        Map<String, Object> props = kafkaProperties.buildProducerProperties(null);
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        // fail fast when the broker is down so the outbox relay can retry later
        props.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000);
        props.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 5000);
        props.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 10000);
        return props;
    }

    @Bean
    public ProducerFactory<String, WorkflowExecutionEvent> producerFactory(KafkaProperties kafkaProperties) {
        JsonSerializer<WorkflowExecutionEvent> valueSerializer = new JsonSerializer<>(AppConfig.plainMapper());
        valueSerializer.setAddTypeInfo(false); // consumers do not depend on our Java class names
        return new DefaultKafkaProducerFactory<>(baseProps(kafkaProperties), new StringSerializer(), valueSerializer);
    }

    @Bean
    public KafkaTemplate<String, WorkflowExecutionEvent> kafkaTemplate(
            ProducerFactory<String, WorkflowExecutionEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }

    /** Only used to forward undeserializable (raw byte) records to the dead letter topic. */
    @Bean
    public KafkaTemplate<String, byte[]> rawKafkaTemplate(KafkaProperties kafkaProperties) {
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(baseProps(kafkaProperties),
                new StringSerializer(), new ByteArraySerializer()));
    }
}
