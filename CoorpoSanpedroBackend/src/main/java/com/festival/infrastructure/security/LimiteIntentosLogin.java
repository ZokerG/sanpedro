package com.festival.infrastructure.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite de intentos fallidos del login del panel (en memoria, una sola instancia del backend):
 * 5 por correo y 20 por IP en 15 minutos. Un login correcto limpia los fallos de ese correo.
 */
@Slf4j
@Component
public class LimiteIntentosLogin {

    static final int MAX_POR_CORREO = 5;
    static final int MAX_POR_IP = 20;
    static final Duration VENTANA = Duration.ofMinutes(15);

    private final Clock reloj;
    private final Map<String, Deque<Instant>> porCorreo = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> porIp = new ConcurrentHashMap<>();

    @Autowired
    public LimiteIntentosLogin() {
        this(Clock.systemUTC());
    }

    LimiteIntentosLogin(Clock reloj) {
        this.reloj = reloj;
    }

    public void verificar(String correo, String ip) {
        if (recientes(porCorreo, clave(correo)) >= MAX_POR_CORREO || recientes(porIp, ip) >= MAX_POR_IP) {
            log.warn("Login bloqueado temporalmente por exceso de intentos fallidos");
            throw new DemasiadosIntentosException();
        }
    }

    public void fallo(String correo, String ip) {
        Instant ahora = reloj.instant();
        registrar(porCorreo, clave(correo), ahora);
        registrar(porIp, ip, ahora);
    }

    public void exito(String correo) {
        porCorreo.remove(clave(correo));
    }

    private static String clave(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }

    private void registrar(Map<String, Deque<Instant>> mapa, String clave, Instant ahora) {
        if (clave == null) return;
        Deque<Instant> cola = mapa.computeIfAbsent(clave, k -> new ArrayDeque<>());
        synchronized (cola) {
            cola.addLast(ahora);
            limpiar(cola);
        }
    }

    private int recientes(Map<String, Deque<Instant>> mapa, String clave) {
        if (clave == null) return 0;
        Deque<Instant> cola = mapa.get(clave);
        if (cola == null) return 0;
        synchronized (cola) {
            limpiar(cola);
            if (cola.isEmpty()) mapa.remove(clave, cola);
            return cola.size();
        }
    }

    private void limpiar(Deque<Instant> cola) {
        Instant limite = reloj.instant().minus(VENTANA);
        while (!cola.isEmpty() && cola.peekFirst().isBefore(limite)) cola.pollFirst();
    }
}
