package com.sportive.common;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	public static ResponseEntity<ErrorResponse> body(HttpStatus status, String code, String message, List<ApiException.FieldError> errors) {
		String traceId = UUID.randomUUID().toString().substring(0, 8);
		return ResponseEntity.status(status).body(new ErrorResponse(code, message, status.value(), traceId, errors));
	}

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ErrorResponse> handleApi(ApiException e) {
		return body(e.getStatus(), e.getCode(), e.getMessage(), e.getErrors());
	}

	@ExceptionHandler(BindException.class)
	public ResponseEntity<ErrorResponse> handleBind(BindException e) {
		List<ApiException.FieldError> errors = e.getFieldErrors().stream()
				.map(f -> new ApiException.FieldError(f.getField(), f.isBindingFailure() ? "형식이 올바르지 않습니다." : f.getDefaultMessage()))
				.toList();
		return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "입력값을 확인해 주세요.", errors);
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
			MissingServletRequestParameterException.class })
	public ResponseEntity<ErrorResponse> handleBadRequest(Exception e) {
		return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "요청 형식이 올바르지 않습니다.", null);
	}

	@ExceptionHandler(MissingRequestHeaderException.class)
	public ResponseEntity<ErrorResponse> handleMissingHeader(MissingRequestHeaderException e) {
		return body(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", e.getHeaderName() + " 헤더가 필요합니다.", null);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException e) {
		return body(HttpStatus.NOT_FOUND, "NOT_FOUND", "요청한 API를 찾을 수 없습니다.", null);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ErrorResponse> handleMethod(HttpRequestMethodNotSupportedException e) {
		return body(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "지원하지 않는 요청 방식입니다.", null);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErrorResponse> handleIntegrity(DataIntegrityViolationException e) {
		log.warn("data integrity violation: {}", e.getMostSpecificCause().getMessage());
		return body(HttpStatus.CONFLICT, "CONFLICT", "요청이 다른 데이터와 충돌했습니다. 다시 시도해 주세요.", null);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleUnknown(Exception e) {
		ResponseEntity<ErrorResponse> res = body(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
				"일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.", null);
		log.error("unhandled error traceId={}", res.getBody().traceId(), e);
		return res;
	}
}
