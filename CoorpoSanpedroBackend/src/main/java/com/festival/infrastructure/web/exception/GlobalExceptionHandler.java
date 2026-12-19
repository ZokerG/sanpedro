package com.festival.infrastructure.web.exception;

import com.festival.infrastructure.logging.Trazas;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Convierte las excepciones en respuestas JSON y deja traza de cada una.
 * Los errores esperados (validaciones, reglas de negocio) se registran en WARN sin stack;
 * los inesperados en ERROR con stack, y al cliente solo se le da un código de referencia.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleResourceNotFoundException(ResourceNotFoundException ex, HttpServletRequest req) {
        log.warn("No encontrado en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return buildErrorResponse(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgumentException(IllegalArgumentException ex, HttpServletRequest req) {
        log.warn("Solicitud rechazada en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return buildErrorResponse(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalStateException(IllegalStateException ex, HttpServletRequest req) {
        // Reglas de negocio (p. ej. "ya tiene entrada registrada"); si trae causa, es una falla técnica envuelta
        if (ex.getCause() != null) {
            log.error("Conflicto en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage(), ex);
        } else {
            log.warn("Conflicto en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        }
        return buildErrorResponse(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest req) {
        log.warn("Acceso denegado en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMessage());
        return buildErrorResponse(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    // Credenciales inválidas en el login web. Se responde 400 y no 401: los clientes
    // interpretan cualquier 401 como sesión expirada.
    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<Map<String, Object>> handleDisabledException(DisabledException ex) {
        log.warn("Inicio de sesión web rechazado: cuenta inactiva");
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "Tu cuenta no se encuentra activa");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleAuthenticationException(AuthenticationException ex) {
        log.warn("Inicio de sesión web rechazado: credenciales incorrectas");
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "Correo o contraseña incorrectos");
    }

    @ExceptionHandler(com.festival.infrastructure.security.DemasiadosIntentosException.class)
    public ResponseEntity<Map<String, Object>> handleDemasiadosIntentos(com.festival.infrastructure.security.DemasiadosIntentosException ex) {
        return buildErrorResponse(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        // Solo los nombres de los campos: los valores pueden ser contraseñas u otros datos personales
        log.warn("Validación fallida en {} {}: campos {}", req.getMethod(), req.getRequestURI(), errors.keySet());

        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", "Datos de entrada inválidos");
        body.put("message", "Existen errores de validación en uno o más campos formales. Por favor revisa 'details'.");
        body.put("details", errors);

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleHttpMessageNotReadableException(HttpMessageNotReadableException ex, HttpServletRequest req) {
        log.warn("Cuerpo ilegible en {} {}: {}", req.getMethod(), req.getRequestURI(), ex.getMostSpecificCause().getClass().getSimpleName());
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "Datos enviados en formato incorrecto. Revise atributos requeridos o valores de catálogo como 'rol'.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleMaxUpload(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        log.warn("Archivo demasiado grande en {} {}", req.getMethod(), req.getRequestURI());
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "El archivo es demasiado grande.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGlobalException(Exception ex, HttpServletRequest req) {
        String referencia = MDC.get(Trazas.MDC_PETICION);
        log.error("Error inesperado en {} {} (referencia {})", req.getMethod(), req.getRequestURI(), referencia, ex);
        // Al cliente no se le envía el mensaje interno: puede revelar detalles del sistema
        return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                "Ha ocurrido un error inesperado" + (referencia != null ? " (referencia " + referencia + ")" : "") + ".");
    }

    private ResponseEntity<Map<String, Object>> buildErrorResponse(HttpStatus status, String message) {
        Map<String, Object> body = new HashMap<>();
        body.put("timestamp", LocalDateTime.now());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
