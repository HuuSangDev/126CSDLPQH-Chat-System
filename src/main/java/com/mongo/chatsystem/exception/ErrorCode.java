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
    INVALID_REQUEST(1009, "Invalid request payload", HttpStatus.BAD_REQUEST),
    CANNOT_CHAT_WITH_YOURSELF(1010, "Cannot create conversation with yourself", HttpStatus.BAD_REQUEST),
    CONVERSATION_NOT_FOUND(1011, "Conversation not found", HttpStatus.NOT_FOUND),
    GROUP_NAME_REQUIRED(1012, "Group conversation requires a name", HttpStatus.BAD_REQUEST),
    CONVERSATION_MEMBERS_REQUIRED(1013, "At least one member is required to create a conversation", HttpStatus.BAD_REQUEST),
    DIRECT_CANNOT_BE_MODIFIED(1014, "Direct conversations cannot be modified", HttpStatus.BAD_REQUEST),
    FORBIDDEN_OPERATION(1015, "Only OWNER or ADMIN can perform this action", HttpStatus.FORBIDDEN),
    EMPTY_UPDATE_REQUEST(1016, "At least one field must be provided for update", HttpStatus.BAD_REQUEST),
    GROUP_NAME_INVALID(1017, "Group name must be between 1 and 100 characters", HttpStatus.BAD_REQUEST),
    INVALID_CURSOR(1018, "Invalid pagination cursor", HttpStatus.BAD_REQUEST),


    MESSAGE_NOT_FOUND(1019, "Message not found", HttpStatus.NOT_FOUND),
    EDIT_WINDOW_EXPIRED(1020, "Message edit window has expired", HttpStatus.UNPROCESSABLE_ENTITY),
    CANNOT_EDIT_NON_TEXT_MESSAGE(1021, "Only TEXT messages can be edited", HttpStatus.BAD_REQUEST),
    CANNOT_EDIT_DELETED_MESSAGE(1022, "Deleted message cannot be edited", HttpStatus.BAD_REQUEST),


    RECALL_WINDOW_EXPIRED(1023, "Message recall window has expired", HttpStatus.UNPROCESSABLE_ENTITY),
    ALREADY_MEMBER(1024, "User is already an active member of this group", HttpStatus.CONFLICT),
    MEMBER_LIMIT_EXCEEDED(1025, "Group member limit exceeded", HttpStatus.BAD_REQUEST),
    NOT_A_GROUP(1026, "Operation is only supported for GROUP conversations", HttpStatus.BAD_REQUEST),
    CANNOT_REMOVE_SELF(1027, "Use /leave endpoint to leave the group yourself", HttpStatus.BAD_REQUEST),
    CANNOT_CHANGE_OWN_ROLE(1028, "You cannot change your own role", HttpStatus.BAD_REQUEST),
    TARGET_NOT_MEMBER(1029, "Target user is not an active member of this conversation", HttpStatus.NOT_FOUND),
    PIN_LIMIT(1030, "Maximum number of pinned conversations reached", HttpStatus.UNPROCESSABLE_ENTITY),
    FORWARD_LIMIT_EXCEEDED(1031, "Cannot forward to more than 5 conversations at once", HttpStatus.BAD_REQUEST),
    CANNOT_FORWARD_DELETED_MESSAGE(1032, "Deleted or recalled messages cannot be forwarded", HttpStatus.BAD_REQUEST);

    private final int code;
    private final String message;
    private final HttpStatusCode statusCode;

    ErrorCode(int code, String message, HttpStatusCode statusCode) {
        this.code = code;
        this.message = message;
        this.statusCode = statusCode;
    }
}
