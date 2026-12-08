package com.aegisgate.trade.http;

import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<?> status(ResponseStatusException exception) {
    return ResponseEntity.status(exception.getStatusCode())
        .body(Map.of("error", String.valueOf(exception.getReason())));
  }

  @ExceptionHandler({
    MethodArgumentNotValidException.class,
    ConstraintViolationException.class,
    MethodArgumentTypeMismatchException.class,
    IllegalArgumentException.class,
    HttpMessageNotReadableException.class
  })
  ResponseEntity<?> invalid(Exception exception) {
    return ResponseEntity.badRequest().body(Map.of("error", "Invalid request parameters"));
  }

  @ExceptionHandler({DuplicateKeyException.class, DataIntegrityViolationException.class})
  ResponseEntity<?> conflict(Exception exception) {
    return ResponseEntity.status(409)
        .body(Map.of("error", "Name already exists or resource is still referenced"));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<?> unexpected(Exception exception) {
    LOG.error("Request failed", exception);
    return ResponseEntity.internalServerError().body(Map.of("error", "Request failed"));
  }
}
