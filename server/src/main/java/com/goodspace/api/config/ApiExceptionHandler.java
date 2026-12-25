package com.goodspace.api.config;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatus(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
                .body(Map.of("message", exception.getReason() == null ? "Request failed." : exception.getReason()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> switch (error.getField()) {
                    case "email" -> "Enter a valid email address.";
                    case "password" -> "Password must be between 8 and 72 characters.";
                    case "passwordBytesValid" -> "Password must not exceed 72 UTF-8 bytes.";
                    case "code" -> "Enter the 6-digit code from the email.";
                    case "name" -> "Name must be 1 to 80 characters.";
                    case "accountType" -> "Choose a residential community or corporate account.";
                    case "propertyName" -> "Property name is required and must be 120 characters or fewer.";
                    case "propertyAddress" -> "Property address is required and must be 500 characters or fewer.";
                    case "phoneNumber" -> "A valid phone number is required.";
                    case "customerMessage" -> "Customer update must be 5,000 characters or fewer.";
                    case "employeeId" -> "Choose an approved Centrix employee to manage the ticket.";
                    default -> "Check the submitted details.";
                })
                .findFirst()
                .orElse("Check the submitted details.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", message));
    }
}
