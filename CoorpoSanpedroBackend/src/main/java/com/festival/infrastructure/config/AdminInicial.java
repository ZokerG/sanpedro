package com.festival.infrastructure.config;

import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.RolRepository;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Super administrador inicial cuando la base no tiene usuarios (primer despliegue).
 * Correo y clave salen de ADMIN_INICIAL_EMAIL / ADMIN_INICIAL_CLAVE; sin ellas no se crea nadie.
 * La clave nunca se escribe en el log.
 */
@Slf4j
@Component
public class AdminInicial {

    static final int CLAVE_MINIMA = 12;

    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final PasswordEncoder encoder;
    private final String email;
    private final String clave;

    @Autowired
    public AdminInicial(UsuarioRepository usuarios, RolRepository roles, PasswordEncoder encoder,
                        @Value("${app.admin-inicial.email:}") String email,
                        @Value("${app.admin-inicial.clave:}") String clave) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.encoder = encoder;
        this.email = email == null ? "" : email.trim();
        this.clave = clave == null ? "" : clave;
    }

    public void crearSiNoHay() {
        if (usuarios.count() > 0) return;
        if (email.isBlank() || clave.isBlank()) {
            log.warn("Base sin usuarios y sin ADMIN_INICIAL_EMAIL / ADMIN_INICIAL_CLAVE: no se crea administrador inicial");
            return;
        }
        if (clave.length() < CLAVE_MINIMA) {
            log.warn("ADMIN_INICIAL_CLAVE debe tener al menos {} caracteres: no se crea administrador inicial", CLAVE_MINIMA);
            return;
        }
        Rol rol = roles.findByNombre("SUPER_ADMIN").orElseThrow();
        usuarios.save(Usuario.builder()
                .nombre("Administrador")
                .apellido("Sistema")
                .email(email)
                .password(encoder.encode(clave))
                .rol(rol)
                .activo(true)
                .build());
        log.info("Administrador inicial creado: {}", Trazas.correo(email));
    }
}
