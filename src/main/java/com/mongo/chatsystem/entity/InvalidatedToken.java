package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;

/**
 * Stores invalidated JWT tokens (logged out or rotated refresh tokens).
 * MongoDB automatically removes expired entries via TTL Index.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "invalidated_tokens")
public class InvalidatedToken {

    @Id
    private String id; // JWT Token ID (jti)

    @Indexed(expireAfter = "0s")
    private Date expiryTime;
}
