package com.mongo.chatsystem.configuration;

import com.mongo.chatsystem.enums.DeleteMessageScope;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

@Component
public class StringToDeleteMessageScopeConverter implements Converter<String, DeleteMessageScope> {

    @Override
    public DeleteMessageScope convert(String source) {
        return DeleteMessageScope.fromString(source);
    }
}

