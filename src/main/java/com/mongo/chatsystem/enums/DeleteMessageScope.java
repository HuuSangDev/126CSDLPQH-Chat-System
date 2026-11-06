package com.mongo.chatsystem.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum DeleteMessageScope {
    ME("me"),
    ALL("all");

    private final String value;

    DeleteMessageScope(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static DeleteMessageScope fromString(String text) {
        if (text == null || text.isBlank()) {
            return ME;
        }
        for (DeleteMessageScope scope : DeleteMessageScope.values()) {
            if (scope.value.equalsIgnoreCase(text.trim()) || scope.name().equalsIgnoreCase(text.trim())) {
                return scope;
            }
        }
        throw new IllegalArgumentException("Invalid delete message scope: " + text + ". Expected 'me' or 'all'");
    }
}

