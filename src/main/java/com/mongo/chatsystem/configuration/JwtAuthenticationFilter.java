package com.mongo.chatsystem.configuration;

import com.mongo.chatsystem.service.AuthenticationService;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final AuthenticationService authenticationService;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        try {
            SignedJWT signedJWT = authenticationService.verifyToken(token, false);
            String username = signedJWT.getJWTClaimsSet().getSubject();
            String userId = (String) signedJWT.getJWTClaimsSet().getClaim("userId");
            String scope = (String) signedJWT.getJWTClaimsSet().getClaim("scope");

            List<SimpleGrantedAuthority> authorities = Collections.emptyList();
            if (StringUtils.hasText(scope)) {
                authorities = Arrays.stream(scope.split(" "))
                        .map(SimpleGrantedAuthority::new)
                        .toList();
            }

            String email = (String) signedJWT.getJWTClaimsSet().getClaim("email");
            if (email == null) {
                email = username;
            }

            JwtUserDetails userPrincipal = new JwtUserDetails(userId, email, authorities);

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    userPrincipal,
                    null,
                    authorities
            );
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (Exception e) {
            log.debug("Invalid or expired JWT token: {}", e.getMessage());
            // Continue filter chain; if endpoint requires authentication, JwtAuthenticationEntryPoint handles it
        }

        filterChain.doFilter(request, response);
    }
}

