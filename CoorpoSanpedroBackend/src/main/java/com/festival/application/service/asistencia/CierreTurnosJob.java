package com.festival.application.service.asistencia;

import com.festival.application.usecase.asistencia.AsistenciaUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada 15 minutos cierra los turnos que quedaron abiertos porque la persona no marcó salida. */
@Slf4j
@Component
@RequiredArgsConstructor
public class CierreTurnosJob {

    private final AsistenciaUseCase asistenciaUseCase;

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT1M")
    public void cerrarTurnosAbandonados() {
        MDC.put("req", "cierre");
        try {
            asistenciaUseCase.cerrarTurnosAbandonados();
        } catch (Exception e) {
            log.error("Error cerrando turnos abandonados: {}", e.getMessage(), e);
        } finally {
            MDC.remove("req");
        }
    }
}
