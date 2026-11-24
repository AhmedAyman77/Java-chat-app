package com.example.chat.utils;

import lombok.Getter;

import java.util.List;

@Getter
public class GlobalResponse<T> {

    public static final String SUCCESS = "success";
    public static final String ERROR = "error";

    private final String status;
    private final T data;
    private final List<ErrorItem> errors;

    private GlobalResponse(String status, T data, List<ErrorItem> errors) {
        this.status = status;
        this.data = data;
        this.errors = errors;
    }

    public static <T> GlobalResponse<T> success(T data) {
        return new GlobalResponse<>(SUCCESS, data, null);
    }

    public static GlobalResponse<Void> error(String message) {
        return new GlobalResponse<>(ERROR, null, List.of(new ErrorItem(message)));
    }

    public record ErrorItem(String message) {}
}
