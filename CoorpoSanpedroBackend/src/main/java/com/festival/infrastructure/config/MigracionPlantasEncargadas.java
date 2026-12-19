package com.festival.infrastructure.config;

import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pasa la planta única de cada encargada (esquema anterior, columna usuarios.planta_id) a la relación
 * de varias plantas. Es idempotente: solo toca a quien aún no tiene plantas en la relación nueva.
 */
@Slf4j
@Component
@Order(10)
@RequiredArgsConstructor
public class MigracionPlantasEncargadas implements ApplicationRunner {

    private final UsuarioRepository usuarioRepository;

    @Override
    @Transactional
    @SuppressWarnings("deprecation")
    public void run(ApplicationArguments args) {
        int migradas = 0;
        for (Usuario u : usuarioRepository.findByPlantaIsNotNull()) {
            if (u.getPlantas().isEmpty()) {
                u.getPlantas().add(u.getPlanta());
                migradas++;
            }
        }
        if (migradas > 0) {
            log.info("Encargadas migradas al esquema de varias plantas: {}", migradas);
        }
    }
}
