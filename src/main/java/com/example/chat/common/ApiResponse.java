package com.example.chat.common;

/**
 * 统一 REST 响应结构（设计文档 3.1 表示层与业务层之间的数据契约）。
 *
 * @param <T> 业务数据类型
 */
public class ApiResponse<T> {

    /** 业务状态码：0 表示成功，非 0 表示失败。 */
    private int code;

    /** 提示信息，失败时直接展示给用户。 */
    private String message;

    /** 业务数据。 */
    private T data;

    public ApiResponse() {
    }

    public ApiResponse(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "OK", data);
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(0, "OK", null);
    }

    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(1, message, null);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
