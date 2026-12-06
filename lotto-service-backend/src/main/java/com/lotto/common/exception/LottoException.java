package com.lotto.common.exception;

import lombok.Getter;

@Getter
public class LottoException extends RuntimeException {

    private final ErrorCode code;
    private final String messageKey;
    private final Object[] messageArguments;

    public LottoException(final ErrorCode code) {
        this(code, code.getMessageKey());
    }

    public LottoException(final ErrorCode code, final String messageKey, final Object... messageArguments) {
        this.code = code;
        this.messageKey = messageKey;
        this.messageArguments = messageArguments;
    }
}
