package com.flowforge.engine;

/** Outcome of running all steps of one execution attempt. */
public record EngineResult(boolean success, String errorMessage) {}
