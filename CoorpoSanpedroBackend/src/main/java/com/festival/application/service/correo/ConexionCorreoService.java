package com.festival.application.service.correo;

import com.festival.application.dto.correo.AutorizarDTO;
import com.festival.application.dto.correo.ConexionCorreoDTO;
import com.festival.entity.ConexionCorreo;
import com.festival.entity.EstadoConexionCorreo;
import com.festival.entity.Usuario;
import com.festival.infrastructure.correo.GmailOAuth;
import com.festival.infrastructure.correo.GmailProperties;
import com.festival.infrastructure.correo.GmailRestBuzon;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.ConexionCorreoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/** Conectar, consultar y desconectar el buzón de Gmail. */
@Slf4j
@Service
public class ConexionCorreoService {

    private final GmailProperties props;
    private final GmailOAuth oauth;
    private final GmailRestBuzon buzon;
    private final ConexionCorreoRepository conexiones;
    private final Clock clock;
    private final boolean iaClasificacion;
    private final boolean iaExtraccion;

    public ConexionCorreoService(GmailProperties props, GmailOAuth oauth, GmailRestBuzon buzon,
                                 ConexionCorreoRepository conexiones, Clock clock,
                                 @Value("${app.ia.openrouter.api-key:}") String openRouterKey) {
        this.props = props;
        this.oauth = oauth;
        this.buzon = buzon;
        this.conexiones = conexiones;
        this.clock = clock;
        this.iaClasificacion = openRouterKey != null && !openRouterKey.isBlank();
        // Clasificación (Jev) y extracción usan la misma llave de OpenRouter
        this.iaExtraccion = this.iaClasificacion;
    }

    @Transactional(readOnly = true)
    public ConexionCorreoDTO estado() {
        return conexiones.findById(ConexionCorreo.ID)
                .map(c -> new ConexionCorreoDTO(props.configurado(), true, c.getCorreo(), c.getEstado().name(),
                        c.getUltimaRevision(), c.getUltimoError(), iaClasificacion, iaExtraccion))
                .orElseGet(() -> new ConexionCorreoDTO(props.configurado(), false, null, null, null, null,
                        iaClasificacion, iaExtraccion));
    }

    public AutorizarDTO autorizar(Usuario usuario) {
        if (!props.configurado()) {
            throw new IllegalStateException("La conexión con Gmail no está configurada en el servidor.");
        }
        return new AutorizarDTO(oauth.urlAutorizacion(oauth.nuevoState(usuario.getEmail())));
    }

    /** Termina el flujo OAuth. Devuelve false si algo falla (el navegador vuelve al panel con un aviso). */
    @Transactional
    public boolean completar(String code, String state) {
        var usuario = oauth.consumirState(state);
        if (usuario.isEmpty() || code == null || code.isBlank() || !props.configurado()) {
            log.warn("Conexión de correo rechazada: state inválido o vencido");
            return false;
        }
        try {
            String refresh = oauth.intercambiarCodigo(code);
            BuzonGmail.PerfilGmail perfil = buzon.perfilCon(refresh);
            ConexionCorreo c = conexiones.findById(ConexionCorreo.ID).orElseGet(ConexionCorreo::new);
            c.setCorreo(perfil.correo());
            c.setRefreshTokenCifrado(props.cifrador().orElseThrow().cifrar(refresh));
            c.setHistoryId(perfil.historyId());
            c.setEstado(EstadoConexionCorreo.CONECTADO);
            c.setConectadoPor(usuario.get());
            c.setConectadoEn(LocalDateTime.now(clock));
            c.setUltimoError(null);
            conexiones.save(c);
            log.info("Correo conectado: buzon={} por={}", Trazas.correo(perfil.correo()), Trazas.correo(usuario.get()));
            return true;
        } catch (Exception e) {
            log.warn("No se pudo completar la conexión de correo: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    @Transactional
    public void desconectar() {
        conexiones.findById(ConexionCorreo.ID).ifPresent(c -> {
            props.cifrador().ifPresent(cif -> {
                try {
                    oauth.revocar(cif.descifrar(c.getRefreshTokenCifrado()));
                } catch (IllegalStateException ignorado) {
                    // Token ilegible: se borra igual.
                }
            });
            conexiones.delete(c);
            log.info("Correo desconectado: buzon={}", Trazas.correo(c.getCorreo()));
        });
    }

    public String urlPanel(boolean exito) {
        return props.appWebUrl() + "/dashboard/contratos?tab=correos&correo=" + (exito ? "conectado" : "error");
    }
}
