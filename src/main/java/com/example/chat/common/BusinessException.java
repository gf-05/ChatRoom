package com.example.chat.common;

/**
 * 业务异常。Service 层用它对可预期的业务失败（用户名重复、非好友、越权访问等）进行统一表达，
 * 由 {@link GlobalExceptionHandler} 转换为标准响应。
 */
public class BusinessException extends RuntimeException {

    /** 业务错误码，默认 1。 */
    private final int code;

    public BusinessException(String message) {
        this(1, message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
