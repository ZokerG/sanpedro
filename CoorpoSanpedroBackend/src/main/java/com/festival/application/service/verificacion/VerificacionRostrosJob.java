package com.festival.application.service.verificacion;

import com.festival.application.dto.verificacion.ResumenVerificacionDTO;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** Cada minuto compara las fotos de las marcaciones pendientes con el registro facial. */
@Slf4j
@Component
@RequiredArgsConstructor
public class VerificacionRostrosJob {

    /** Con la verificación apagada, cada cuánto se recuerda en el log que hay marcaciones esperando. */
    private static final Duration AVISO_APAGADA = Duration.ofHours(1);

    private final VerificacionUseCase verificacionUseCase;
    private Instant ultimoAviso = Instant.EPOCH;

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT45S")
    public void verificarPendientes() {
        MDC.put("req", "verif");
        try {
            ResumenVerificacionDTO r = verificacionUseCase.resumen();
            if (!r.habilitada()) {
                if (r.pendientes() > 0 && Instant.now().isAfter(ultimoAviso.plus(AVISO_APAGADA))) {
                    log.info("Verificación facial apagada: {} marcación(es) esperando (se verificarán al activarla)", r.pendientes());
                    ultimoAviso = Instant.now();
                }
                return;
            }
            verificacionUseCase.procesarPendientes();
        } catch (Exception e) {
            log.error("Error en la verificación facial: {}", e.getMessage(), e);
        } finally {
            MDC.remove("req");
        }
    }
}
