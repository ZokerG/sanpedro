package com.festival.infrastructure.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Registra cada petición al API: método, ruta (sin parámetros), estado, duración y usuario.
 * Le asigna un identificador corto que aparece en todas las líneas de log de esa petición
 * y se devuelve en el encabezado X-Request-Id (útil para rastrear un error que reporta alguien).
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TrazaPeticionesFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = request.getRequestURI();
        return "OPTIONS".equals(request.getMethod())
                || !ruta.startsWith("/api/")
                || ruta.startsWith("/api/swagger") || ruta.startsWith("/api/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String id = UUID.randomUUID().toString().substring(0, 8);
        MDC.put(Trazas.MDC_PETICION, id);
        response.setHeader("X-Request-Id", id);
        long inicio = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long ms = (System.nanoTime() - inicio) / 1_000_000;
            int estado = response.getStatus();
            Object usuario = request.getAttribute(Trazas.ATRIBUTO_USUARIO);
            String linea = String.format("%s %s → %d (%d ms) usuario=%s",
                    request.getMethod(), request.getRequestURI(), estado, ms, usuario != null ? usuario : "anónimo");
            if (estado >= 500) log.error(linea);
            else if (estado >= 400) log.warn(linea);
            else if ("GET".equals(request.getMethod())) log.debug(linea); // consultas: solo en nivel DEBUG
            else log.info(linea);
            if (ms > 5000) log.warn("Petición lenta: {} {} tardó {} ms", request.getMethod(), request.getRequestURI(), ms);
            MDC.remove(Trazas.MDC_PETICION);
        }
    }
}
