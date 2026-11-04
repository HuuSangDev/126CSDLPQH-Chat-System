package com.mongo.chatsystem.configuration;

import com.mongo.chatsystem.exception.AppException;
import com.mongo.chatsystem.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class SecurityUserProvider {

    /**
     * Lấy userId của user hiện tại từ SecurityContext (trả về String - MongoDB ObjectId).
     */
    public String getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof JwtUserDetails jwtUserDetails) {
            return jwtUserDetails.getUserId();
        }
        if (principal instanceof UserPrincipal userPrincipal) {
            return userPrincipal.getId();
        }

        throw new AppException(ErrorCode.UNAUTHENTICATED);
    }

    /**
     * Lấy username của user hiện tại từ SecurityContext.
     */
    public String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof JwtUserDetails jwtUserDetails) {
            return jwtUserDetails.getUsername();
        }
        if (principal instanceof UserPrincipal userPrincipal) {
            return userPrincipal.getUsername();
        }

        return authentication.getName();
    }

    /**
     * Lấy JwtUserDetails của user hiện tại từ SecurityContext.
     */
    public JwtUserDetails getCurrentUserDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof JwtUserDetails jwtUserDetails) {
            return jwtUserDetails;
        }

        throw new AppException(ErrorCode.UNAUTHENTICATED);
    }

    /**
     * Lấy email của user hiện tại từ SecurityContext.
     */
    public String getCurrentUserEmail() {
        JwtUserDetails details = getCurrentUserDetails();
        return details != null ? details.getEmail() : null;
    }
}
