package com.exciting.vvue.common.exception.handler.dto;

import com.exciting.vvue.common.exception.ErrorCode;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ErrorResponse {

    private final int status;
    private final String code;
    private final String message;

    private final Instant timestamp;

    public static ErrorResponse of(int status, String message) {
        return new ErrorResponse(status, null, message, Instant.now());
    }

    public static ErrorResponse of(ErrorCode errorCode, String message) {
        return new ErrorResponse(
                errorCode.getHttpStatus().value(),
                errorCode.getCode(),
                message,
                Instant.now()
        );
    }
}