package com.flowforge.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Typed view of the "flowforge.*" section of application.yml. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "flowforge")
public class FlowForgeProperties {

    private Jwt jwt = new Jwt();
    private BootstrapAdmin bootstrapAdmin = new BootstrapAdmin();
    private Cors cors = new Cors();
    private Kafka kafka = new Kafka();
    private Outbox outbox = new Outbox();
    private Execution execution = new Execution();
    private Cache cache = new Cache();

    @Getter @Setter
    public static class Jwt {
        private String secret;
        private long accessTokenExpirationMinutes = 30;
        private long refreshTokenExpirationDays = 7;
    }

    @Getter @Setter
    public static class BootstrapAdmin {
        private String email;
        private String password;
    }

    @Getter @Setter
    public static class Cors {
        private String allowedOrigins = "http://localhost:3000";
    }

    @Getter @Setter
    public static class Kafka {
        private String workflowExecutionTopic = "workflow-execution";
        private String deadLetterTopic = "workflow-execution.DLT";
        private String consumerGroup = "flowforge-workflow-executors";
        private int partitions = 3;
        private int consumerConcurrency = 3;
        private int consumerRetryAttempts = 3;
        private long consumerRetryBackoffMs = 2000;
    }

    @Getter @Setter
    public static class Outbox {
        private long relayIntervalMs = 3000;
        private long minAgeSeconds = 5;
    }

    @Getter @Setter
    public static class Execution {
        private int maxRetries = 3;
        private int maxDelaySeconds = 60;
        private Http http = new Http();
    }

    @Getter @Setter
    public static class Http {
        private int defaultTimeoutSeconds = 30;
        private int maxResponseChars = 10000;
        private boolean allowPrivateAddresses = false;
    }

    @Getter @Setter
    public static class Cache {
        private long workflowTtlMinutes = 10;
        private long stepsTtlMinutes = 10;
        private long analyticsTtlSeconds = 60;
    }
}
