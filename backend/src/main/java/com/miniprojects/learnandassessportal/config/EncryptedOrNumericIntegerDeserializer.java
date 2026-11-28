package com.miniprojects.learnandassessportal.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import org.springframework.boot.jackson.JsonComponent;

import java.io.IOException;

/**
 * Jackson deserializer allowing JSON Integer fields (such as courseId) to be supplied
 * as either a standard numeric Integer or an authenticated encrypted URL token.
 */
@JsonComponent
public class EncryptedOrNumericIntegerDeserializer extends JsonDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
            return p.getIntValue();
        }
        String text = p.getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.matches("^[0-9]+$")) {
            return Integer.parseInt(trimmed);
        }
        try {
            return UrlEncryptionService.decryptCourseStatic(trimmed);
        } catch (Exception ex) {
            throw new InvalidFormatException(p, "Invalid or tampered course identifier token", trimmed, Integer.class);
        }
    }
}

