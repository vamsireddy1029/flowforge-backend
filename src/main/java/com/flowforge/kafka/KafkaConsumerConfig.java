package com.flowforge.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.flowforge.config.AppConfig;
import com.flowforge.config.FlowForgeProperties;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import java.util.Map;

@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
@Configuration
public class KafkaConsumerConfig {

    @Bean
    public ConsumerFactory<String, WorkflowExecutionEvent> consumerFactory(KafkaProperties kafkaProperties,
                                                                           FlowForgeProperties props) {
        Map<String, Object> cfg = kafkaProperties.buildConsumerProperties(null);
        cfg.put(ConsumerConfig.GROUP_ID_CONFIG, props.getKafka().getConsumerGroup());
        cfg.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        cfg.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false); // offsets are committed after the listener returns
        // a workflow can contain DELAY steps, so allow long processing before the broker assumes we are dead
        cfg.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, 600_000);
        cfg.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 10);

        JsonDeserializer<WorkflowExecutionEvent> json =
                new JsonDeserializer<>(WorkflowExecutionEvent.class, AppConfig.plainMapper(), false);
        json.addTrustedPackages("com.flowforge.kafka");
        // a malformed message becomes a handled error (-> DLT) instead of an endless poll loop
        return new DefaultKafkaConsumerFactory<>(cfg, new StringDeserializer(), new ErrorHandlingDeserializer<>(json));
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, WorkflowExecutionEvent> kafkaListenerContainerFactory(
            ConsumerFactory<String, WorkflowExecutionEvent> consumerFactory,
            DefaultErrorHandler kafkaConsumerErrorHandler, FlowForgeProperties props) {
        ConcurrentKafkaListenerContainerFactory<String, WorkflowExecutionEvent> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(props.getKafka().getConsumerConcurrency());
        factory.setCommonErrorHandler(kafkaConsumerErrorHandler);
        return factory;
    }
}
