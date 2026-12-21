package com.flowforge.redis;

public final class CacheNames {
    /** Workflow details, key = workflow id. */
    public static final String WORKFLOWS = "workflows";
    /** Ordered step definitions of one workflow, key = workflow id. */
    public static final String WORKFLOW_STEPS = "workflowSteps";
    /** Aggregated analytics, short TTL. */
    public static final String ANALYTICS = "analytics";

    private CacheNames() {}
}
