package com.lotto.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "error.invalid-request"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "error.unauthorized"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "error.not-found"),
    CONFLICT(HttpStatus.CONFLICT, "error.conflict"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "error.internal-error");

    private final HttpStatus status;
    private final String messageKey;

    public static ErrorCode fromStatus(final HttpStatusCode status) {
        for (final ErrorCode code : values()) {
            if (status.isSameCodeAs(code.status)) {
                return code;
            }
        }
        return status.is4xxClientError() ? INVALID_REQUEST : INTERNAL_ERROR;
    }
}
