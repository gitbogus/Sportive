package com.sportive.common;

import java.util.List;
import org.springframework.http.HttpStatus;

/** 업무 오류 — 응답 형식은 5-1 공통 오류 응답(code, message, status, errors)을 따른다. */
public class ApiException extends RuntimeException {

	public record FieldError(String field, String reason) {
	}

	private final HttpStatus status;
	private final String code;
	private final List<FieldError> errors;

	public ApiException(HttpStatus status, String code, String message, List<FieldError> errors) {
		super(message);
		this.status = status;
		this.code = code;
		this.errors = errors == null || errors.isEmpty() ? null : List.copyOf(errors);
	}

	public ApiException(HttpStatus status, String code, String message) {
		this(status, code, message, null);
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

	public List<FieldError> getErrors() {
		return errors;
	}

	public static ApiException validation(String message) {
		return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
	}

	public static ApiException validation(String message, String field, String reason) {
		return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, List.of(new FieldError(field, reason)));
	}

	public static ApiException notFound(String code, String message) {
		return new ApiException(HttpStatus.NOT_FOUND, code, message);
	}

	public static ApiException conflict(String code, String message) {
		return new ApiException(HttpStatus.CONFLICT, code, message);
	}

	public static ApiException forbidden(String message) {
		return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
	}
}
