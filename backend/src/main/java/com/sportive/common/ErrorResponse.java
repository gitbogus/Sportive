package com.sportive.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String code, String message, int status, String traceId, List<ApiException.FieldError> errors) {
}
