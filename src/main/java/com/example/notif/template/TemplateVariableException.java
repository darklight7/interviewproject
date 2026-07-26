package com.example.notif.template;

import java.util.List;
import java.util.Set;

import com.example.notif.common.ApiException;

/**
 * A template could not be rendered with the supplied variables.
 *
 * <p>Surfaces as 422: the request was well-formed, but the variables do not satisfy the template.
 */
public class TemplateVariableException extends ApiException {

    private final List<String> missingVariables;

    public TemplateVariableException(String message) {
        super(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity", message);
        this.missingVariables = List.of();
    }

    private TemplateVariableException(String message, Set<String> missing) {
        super(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity", message);
        this.missingVariables = List.copyOf(missing);
    }

    /** Reports every missing variable at once, so a caller can fix them in a single round trip. */
    public static TemplateVariableException missing(Set<String> missing) {
        return new TemplateVariableException(
                "Missing template variables: %s".formatted(String.join(", ", missing)), missing);
    }

    public List<String> getMissingVariables() {
        return missingVariables;
    }
}
