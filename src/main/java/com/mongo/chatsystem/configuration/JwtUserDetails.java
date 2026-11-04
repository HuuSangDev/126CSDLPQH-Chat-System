package com.mongo.chatsystem.configuration;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serializable;
import java.security.Principal;
import java.util.Collection;
import java.util.UUID;

@Getter
public class JwtUserDetails implements UserDetails, Principal, Serializable {

    private final String userId;
    private final String email;
    private final Collection<? extends GrantedAuthority> authorities;

    public JwtUserDetails(String userId, String email, Collection<? extends GrantedAuthority> authorities) {
        this.userId = userId;
        this.email = email;
        this.authorities = authorities;
    }

    public JwtUserDetails(UUID userId, String email, Collection<? extends GrantedAuthority> authorities) {
        this.userId = userId != null ? userId.toString() : null;
        this.email = email;
        this.authorities = authorities;
    }

    @Override
    public String getName() {
        return userId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email != null ? email : userId;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}

