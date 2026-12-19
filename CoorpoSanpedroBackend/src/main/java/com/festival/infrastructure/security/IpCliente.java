package com.festival.infrastructure.security;

import jakarta.servlet.http.HttpServletRequest;

/** IP real del cliente. En producción Caddy la pone en X-Forwarded-For (y descarta la que envíe el cliente). */
public final class IpCliente {
    private IpCliente() {}

    public static String de(HttpServletRequest http) {
        String reenviada = http.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) return reenviada.split(",")[0].trim();
        return http.getRemoteAddr();
    }
}
