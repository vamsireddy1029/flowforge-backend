package com.flowforge.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Envelope returned by every successful endpoint. */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Standard success envelope")
public class ApiResponse<T> {

    @Schema(example = "true")
    private boolean success;
    @Schema(example = "Workflow created successfully")
    private String message;
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private T data;
    private LocalDateTime timestamp;

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, LocalDateTime.now());
    }

    public static <T> ApiResponse<T> ok(T data) {
        return ok("Success", data);
    }
}
