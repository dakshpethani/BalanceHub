package com.balancehub.auth;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import java.util.*;

@RestControllerAdvice
public class Problems {
    public static class Failure extends RuntimeException {
        final int status;
        final int retryAfter;
        public Failure(int status, String code) {
            this(status, code, 900);
        }
        public Failure(int status, String code, int retryAfter) {
            super(code);
            this.status = status;
            this.retryAfter = retryAfter;
        }
    }

    public static Map<String,Object> body(int status, String code, List<String> fields) {
        String title = HttpStatus.valueOf(status).getReasonPhrase();
        return Map.of("type","about:blank","title",title,"status",status,"code",code,
                "detail",title,"requestId",UUID.randomUUID(),"fieldErrors",fields);
    }

    @ExceptionHandler(Failure.class)
    ResponseEntity<?> failure(Failure ex) {
        var response = ResponseEntity.status(ex.status).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (ex.status == 429) response.header("Retry-After", Integer.toString(ex.retryAfter));
        return response.body(body(ex.status, ex.getMessage(), List.of()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> invalid(Exception ex) {
        var fields = ex instanceof MethodArgumentNotValidException v
                ? v.getBindingResult().getFieldErrors().stream().map(e -> e.getField()).distinct().toList()
                : List.<String>of();
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body(400, "VALIDATION_ERROR", fields));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(Exception ex) {
        return ResponseEntity.internalServerError().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body(500, "INTERNAL_ERROR", List.of()));
    }
}
