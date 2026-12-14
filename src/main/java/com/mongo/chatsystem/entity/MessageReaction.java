package com.mongo.chatsystem.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageReaction {

    private String emoji;

    @Builder.Default
    private List<String> userIds = new ArrayList<>();
}
