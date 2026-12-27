package com.labbooking.common;

import org.springframework.http.HttpStatus;

public class BizException extends RuntimeException {
    private final int code;
    private final HttpStatus status;
    private final Object data;

    public BizException(HttpStatus status, int code, String message) {
        this(status, code, message, null);
    }

    public BizException(HttpStatus status, int code, String message, Object data) {
        super(message);
        this.status = status;
        this.code = code;
        this.data = data;
    }

    public int getCode() { return code; }
    public HttpStatus getStatus() { return status; }
    public Object getData() { return data; }
}
