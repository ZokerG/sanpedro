package com.festival.application.service.correo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada 2 minutos revisa el buzón conectado en busca de correos de clientes. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RevisionCorreoJob {

    private final CorreoService correoService;

    @Scheduled(fixedDelayString = "PT2M", initialDelayString = "PT1M")
    public void revisar() {
        MDC.put("req", "correo");
        try {
            correoService.revisar();
        } catch (Exception e) {
            log.error("Error en la revisión del correo: {}", e.getClass().getSimpleName());
        } finally {
            MDC.remove("req");
        }
    }
}
