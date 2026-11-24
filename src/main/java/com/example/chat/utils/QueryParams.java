package com.example.chat.utils;

import org.springframework.web.reactive.function.server.ServerRequest;

public final class QueryParams {

    private QueryParams() {
    }

    public static int integer(ServerRequest request, String name, int defaultValue, int min, int max) {
        return request.queryParam(name)
                .map(raw -> parse(name, raw, min, max))
                .orElse(defaultValue);
    }

    private static int parse(String name, String raw, int min, int max) {
        int value;

        try {
            value = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw CustomException.badRequest(name + " must be a number");
        }

        if (value < min || value > max) {
            throw CustomException.badRequest(name + " must be between " + min + " and " + max);
        }

        return value;
    }
}
