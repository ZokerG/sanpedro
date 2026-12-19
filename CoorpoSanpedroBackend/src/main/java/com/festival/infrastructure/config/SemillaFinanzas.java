package com.festival.infrastructure.config;

import com.festival.entity.CategoriaGasto;
import com.festival.entity.ConfigFinanzas;
import com.festival.infrastructure.persistence.repository.CategoriaGastoRepository;
import com.festival.infrastructure.persistence.repository.ConfigFinanzasRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Categorías iniciales y el tope de aprobación (1.000.000) si aún no existen. Idempotente. */
@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class SemillaFinanzas implements ApplicationRunner {

    private static final List<String> CATEGORIAS = List.of("Insumos", "Transporte", "Alimentación",
            "Herramientas y equipos", "Mantenimiento", "Servicios", "Dotación y EPP", "Otros");

    private final CategoriaGastoRepository categoriaRepository;
    private final ConfigFinanzasRepository configRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (categoriaRepository.count() == 0) {
            CATEGORIAS.forEach(n -> categoriaRepository.save(new CategoriaGasto(n)));
            log.info("Categorías de gasto iniciales creadas: {}", CATEGORIAS.size());
        }
        if (!configRepository.existsById(ConfigFinanzas.ID)) {
            ConfigFinanzas c = new ConfigFinanzas();
            c.setTopeAprobacion(new BigDecimal("1000000"));
            configRepository.save(c);
            log.info("Tope de aprobación de compras inicial: 1000000");
        }
    }
}
