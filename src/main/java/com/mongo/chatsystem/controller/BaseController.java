package com.mongo.chatsystem.controller;

import com.mongo.chatsystem.configuration.UserPrincipal;
import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Controller cơ sở cung cấp các hàm dùng chung để bóc tách thông tin người dùng từ JWT.
 */
public abstract class BaseController {

    /**
     * Lấy userId của người dùng hiện tại từ JWT token trong SecurityContext.
     */
    protected String getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof UserPrincipal userPrincipal) {
            return userPrincipal.getId();
        }

        throw new AppException(ErrorCode.UNAUTHENTICATED);
    }

    /**
     * Lấy username của người dùng hiện tại từ JWT token.
     */
    protected String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return authentication.getName();
    }
}

