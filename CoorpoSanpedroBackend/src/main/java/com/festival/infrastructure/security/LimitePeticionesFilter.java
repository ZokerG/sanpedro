package com.festival.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite general de peticiones por IP (cubeta de fichas): N por minuto, recargándose de forma continua.
 * Corre antes de la seguridad, así que también frena peticiones sin sesión. N = 0 lo desactiva.
 * En memoria: vale para una sola instancia del backend.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class LimitePeticionesFilter extends OncePerRequestFilter {

    private static final int MAX_IPS = 20_000;

    private final int porMinuto;
    private final Clock reloj;
    private final Map<String, Cubeta> cubetas = new ConcurrentHashMap<>();

    @Autowired
    public LimitePeticionesFilter(@Value("${app.limite.peticiones-por-minuto:600}") int porMinuto) {
        this(porMinuto, Clock.systemUTC());
    }

    LimitePeticionesFilter(int porMinuto, Clock reloj) {
        this.porMinuto = Math.max(0, porMinuto);
        this.reloj = reloj;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return porMinuto == 0 || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String ip = IpCliente.de(req);
        long ahora = reloj.instant().toEpochMilli();
        if (cubetas.size() > MAX_IPS) limpiar(ahora);
        Cubeta c = cubetas.computeIfAbsent(ip, k -> new Cubeta(porMinuto, ahora));
        if (c.tomar(porMinuto, ahora)) {
            chain.doFilter(req, res);
            return;
        }
        if (c.avisar(ahora)) log.warn("Límite de peticiones superado ({} por minuto) desde una IP", porMinuto);
        res.setStatus(429);
        res.setHeader("Retry-After", String.valueOf(Math.max(1, 60 / Math.max(1, porMinuto))));
        res.setContentType("application/json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("{\"error\":\"Too Many Requests\",\"status\":429,"
                + "\"message\":\"Demasiadas peticiones. Espera un momento e inténtalo de nuevo.\",\"timestamp\":\""
                + Instant.ofEpochMilli(ahora) + "\"}");
    }

    /** Quita las IPs que llevan más de 2 minutos sin pedir nada (ya tendrían la cubeta llena). */
    private void limpiar(long ahora) {
        cubetas.entrySet().removeIf(e -> ahora - e.getValue().ultimo > 120_000);
    }

    static final class Cubeta {
        private double fichas;
        private long ultimo;
        private long ultimoAviso;

        Cubeta(int capacidad, long ahora) {
            this.fichas = capacidad;
            this.ultimo = ahora;
        }

        synchronized boolean tomar(int capacidad, long ahora) {
            fichas = Math.min(capacidad, fichas + (ahora - ultimo) * capacidad / 60_000.0);
            ultimo = ahora;
            if (fichas >= 1) {
                fichas -= 1;
                return true;
            }
            return false;
        }

        /** Un aviso en el log por IP cada minuto como mucho, para no llenarlo durante un ataque. */
        synchronized boolean avisar(long ahora) {
            if (ahora - ultimoAviso < 60_000) return false;
            ultimoAviso = ahora;
            return true;
        }
    }
}
