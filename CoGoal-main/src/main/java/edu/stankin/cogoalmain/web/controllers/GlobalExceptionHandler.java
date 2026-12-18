package edu.stankin.cogoalmain.web.controllers;

import org.springframework.http.*;
import edu.stankin.cogoalmain.service.DomainError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import java.util.*;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(DomainError.class)
    ResponseEntity<?> domain(DomainError error) {
        var details = error.field == null ? List.of() : List.of(Map.of("field", error.field, "message", error.getMessage()));
        return ResponseEntity.status(error.status).body(Map.of(
                "code", error.code, "message", error.getMessage(), "details", details));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var fields=exception.getBindingResult().getFieldErrors().stream()
                .map(error->Map.of("field",error.getField(),"message","Некорректное значение")).distinct().toList();
        return ResponseEntity.badRequest().body(Map.of("code","VALIDATION_ERROR","message","Проверьте заполнение полей","details",fields));
    }
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.status(status).headers(headers)
                .body(Map.of("code","REQUEST_ERROR","message","Некорректный запрос","details",List.of()));
    }
}
