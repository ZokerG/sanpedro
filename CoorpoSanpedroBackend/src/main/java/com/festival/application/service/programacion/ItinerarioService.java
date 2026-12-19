package com.festival.application.service.programacion;

import com.festival.infrastructure.correo.CorreoItinerario;
import com.festival.infrastructure.correo.EnviadorCorreo;
import com.festival.infrastructure.logging.Trazas;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * "Enviar itinerarios": correo de la semana a cada trabajador con cambios sin avisar. Sin transacción propia: los datos
 * se leen antes y cada trabajador se marca como avisado justo después de su correo ({@link ItinerarioDatos}).
 */
@Slf4j
@Service
public class ItinerarioService {

    /** Nombres de quienes no tienen correo o a quienes falló el envío. */
    public record ResultadoEnvio(int enviados, List<String> sinCorreo, List<String> fallidos) {}

    private final ItinerarioDatos datos;
    private final ProgramacionService programacion;
    private final EnviadorCorreo enviador;

    public ItinerarioService(ItinerarioDatos datos, ProgramacionService programacion, EnviadorCorreo enviador) {
        this.datos = datos;
        this.programacion = programacion;
        this.enviador = enviador;
    }

    public ResultadoEnvio enviarSemana(LocalDate lunes, String usuario) {
        if (!enviador.disponible()) throw new IllegalArgumentException("El envío de correos no está configurado en el servidor.");
        List<ItinerarioDatos.Aviso> avisos = datos.pendientes(lunes);
        EnviadorCorreo.Contexto c = enviador.contexto();
        // Se toma antes de enviar: un cambio hecho mientras se envía queda posterior y sigue pendiente de avisar
        LocalDateTime ahora = programacion.ahora();
        int enviados = 0;
        List<String> sinCorreo = new ArrayList<>(), fallidos = new ArrayList<>();
        for (ItinerarioDatos.Aviso a : avisos) {
            if (a.email() == null) {
                sinCorreo.add(a.nombre());
                continue;
            }
            try {
                enviador.enviar(a.email(), CorreoItinerario.construir(new CorreoItinerario.Datos(c.empresa(), c.hayLogo(),
                        a.primerNombre(), lunes, a.dias())));
            } catch (Exception ex) {
                fallidos.add(a.nombre());
                log.warn("Itinerario: no se pudo avisar al trabajador {}: {}", a.personalId(), ex.getClass().getSimpleName());
                continue;
            }
            enviados++;
            try {
                datos.marcarAvisados(a.asignaciones(), ahora);
            } catch (Exception ex) {
                log.error("Itinerario: correo enviado al trabajador {} pero no se pudo marcar como avisado: {}",
                        a.personalId(), ex.getClass().getSimpleName());
            }
        }
        log.info("Itinerarios de la semana del {}: {} enviados, {} sin correo, {} fallidos (usuario {})",
                lunes, enviados, sinCorreo.size(), fallidos.size(), Trazas.correo(usuario));
        return new ResultadoEnvio(enviados, sinCorreo, fallidos);
    }
}
