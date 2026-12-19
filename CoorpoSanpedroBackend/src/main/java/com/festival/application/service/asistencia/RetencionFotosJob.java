package com.festival.application.service.asistencia;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada día a las 3 a. m. (Bogotá) borra las fotos de marcaciones de más de 3 días ya revisadas o sin novedad. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RetencionFotosJob {

    private final RetencionFotosService retencionFotosService;

    @Scheduled(cron = "0 0 3 * * *", zone = "America/Bogota")
    public void eliminarFotosVencidas() {
        MDC.put("req", "fotos");
        try {
            retencionFotosService.eliminarFotosVencidas();
        } catch (Exception e) {
            log.error("Error eliminando fotos vencidas: {}", e.getMessage(), e);
        } finally {
            MDC.remove("req");
        }
    }
}
