package com.festival.application.service.personal;

import com.festival.application.service.programacion.SemanaProgramacionService;
import com.festival.entity.Personal;
import com.festival.entity.Turno;
import com.festival.infrastructure.correo.CorreoBienvenida;
import com.festival.infrastructure.correo.EnviadorCorreo;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Correo de bienvenida al trabajador recién dado de alta. Nunca hace fallar el alta. */
@Slf4j
@Service
public class BienvenidaService {

    private final PersonalRepository personal;
    private final EnviadorCorreo enviador;

    public BienvenidaService(PersonalRepository personal, EnviadorCorreo enviador) {
        this.personal = personal;
        this.enviador = enviador;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void enviarA(Long personalId) {
        try {
            Personal p = personal.findById(personalId).orElse(null);
            if (p == null || p.getEmail() == null || p.getEmail().isBlank()) {
                log.debug("Bienvenida: trabajador {} sin correo, no se envía", personalId);
                return;
            }
            if (!enviador.disponible()) {
                log.info("Bienvenida: envío de correos no configurado, trabajador {} sin aviso", personalId);
                return;
            }
            EnviadorCorreo.Contexto c = enviador.contexto();
            Turno t = p.getTurno() != null && p.getTurno().isActivo() ? p.getTurno() : null;
            String turno = t == null ? null : t.getNombre()
                    + (SemanaProgramacionService.horario(t) != null ? " · " + SemanaProgramacionService.horario(t) : "");
            enviador.enviar(p.getEmail().strip(), CorreoBienvenida.construir(new CorreoBienvenida.Datos(c.empresa(), c.hayLogo(),
                    p.getPrimerNombre(), p.getCargo() != null ? p.getCargo().getNombre() : null,
                    p.getPlanta() != null ? p.getPlanta().getNombre() : null,
                    p.getPlanta() != null ? p.getPlanta().getDireccion() : null, turno)));
            log.info("Bienvenida enviada al trabajador {} ({})", personalId, Trazas.correo(p.getEmail()));
        } catch (Exception ex) {
            log.warn("Bienvenida: no se pudo enviar al trabajador {}: {}", personalId, ex.getClass().getSimpleName());
        }
    }
}
