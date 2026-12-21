package com.flowforge.engine;

/** Thrown by a step when it fails; the message is stored in the execution log. */
public class StepExecutionException extends Exception {
    public StepExecutionException(String message) { super(message); }
    public StepExecutionException(String message, Throwable cause) { super(message, cause); }
}
