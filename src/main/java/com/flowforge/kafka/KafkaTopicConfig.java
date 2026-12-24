package com.flowforge.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.flowforge.config.FlowForgeProperties;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** Topics are created at startup by KafkaAdmin (single broker => replication factor 1). */
@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
@Configuration
@RequiredArgsConstructor
public class KafkaTopicConfig {

    private final FlowForgeProperties props;

    @Bean
    public NewTopic workflowExecutionTopic() {
        return TopicBuilder.name(props.getKafka().getWorkflowExecutionTopic())
                .partitions(props.getKafka().getPartitions()).replicas(1).build();
    }

    @Bean
    public NewTopic workflowExecutionDeadLetterTopic() {
        return TopicBuilder.name(props.getKafka().getDeadLetterTopic()).partitions(1).replicas(1).build();
    }
}
