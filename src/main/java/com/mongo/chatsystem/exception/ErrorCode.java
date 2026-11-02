package com.mongo.chatsystem.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {
    UNCATEGORIZED_EXCEPTION(9999, "Uncategorized system error", HttpStatus.INTERNAL_SERVER_ERROR),
    UNAUTHENTICATED(1001, "Authentication required", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED(1002, "You do not have permission to access this resource", HttpStatus.FORBIDDEN),
    USER_EXISTED(1003, "Username already exists", HttpStatus.BAD_REQUEST),
    EMAIL_EXISTED(1004, "Email is already in use", HttpStatus.BAD_REQUEST),
    USER_NOT_EXISTED(1005, "User not found", HttpStatus.NOT_FOUND),
    PASSWORD_INCORRECT(1006, "Incorrect password", HttpStatus.BAD_REQUEST),
    INVALID_TOKEN(1007, "Token is invalid or has expired", HttpStatus.UNAUTHORIZED),
    USER_INACTIVE(1008, "User account is inactive or blocked", HttpStatus.FORBIDDEN),
    INVALID_REQUEST(1009, "Invalid request payload", HttpStatus.BAD_REQUEST);

    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;

    ErrorCode(int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }
}
