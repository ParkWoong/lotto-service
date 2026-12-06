package com.lotto.common.exception;

import java.util.Locale;

import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.validation.ConstraintViolationException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@ControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final MessageSource messages;

    @ExceptionHandler({ConstraintViolationException.class, IllegalArgumentException.class})
    public ResponseEntity<ErrorResponse> handleInvalidRequest() {
        return response(ErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(LottoException.class)
    public ResponseEntity<ErrorResponse> handleLottoException(final LottoException exception) {
        final String message = messages.getMessage(
                exception.getMessageKey(), exception.getMessageArguments(), Locale.KOREAN);
        return ResponseEntity.status(exception.getCode().getStatus())
                .body(new ErrorResponse(exception.getCode(), message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpectedException(final Exception exception) {
        log.error("[ERROR] unexpected exception", exception);
        return response(ErrorCode.INTERNAL_ERROR);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            final Exception exception, final Object body, final HttpHeaders headers,
            final HttpStatusCode status, final WebRequest request) {
        return super.handleExceptionInternal(exception, error(ErrorCode.fromStatus(status)), headers, status, request);
    }

    private ResponseEntity<ErrorResponse> response(final ErrorCode code) {
        return ResponseEntity.status(code.getStatus()).body(error(code));
    }

    private ErrorResponse error(final ErrorCode code) {
        return new ErrorResponse(code, messages.getMessage(code.getMessageKey(), null, Locale.KOREAN));
    }
}
