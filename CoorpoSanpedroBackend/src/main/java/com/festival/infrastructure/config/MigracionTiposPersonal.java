package com.festival.infrastructure.config;

import com.festival.application.service.configuracion.TipoPersonalService;
import com.festival.entity.TipoPersonal;
import com.festival.infrastructure.persistence.repository.TipoPersonalRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * El tipo de personal pasó de una lista fija en el código (columna de texto personal.tipo_personal)
 * al catálogo tipos_personal. Al arrancar:
 *  1. Si el catálogo está vacío, lo llena con los cinco tipos de siempre.
 *  2. Si aún existe la columna vieja, pasa cada valor al catálogo y enlaza a cada trabajador
 *     (personal.tipo_personal_id). La columna vieja se conserva, pero deja de ser obligatoria.
 * Es idempotente: en los siguientes arranques no cambia nada.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MigracionTiposPersonal implements ApplicationRunner {

    static final List<String> INICIALES = List.of("Operario", "Supervisor", "Mantenimiento", "Calidad", "Administrativo");

    private final JdbcTemplate jdbc;
    private final TipoPersonalRepository tipos;

    public MigracionTiposPersonal(JdbcTemplate jdbc, TipoPersonalRepository tipos) {
        this.jdbc = jdbc;
        this.tipos = tipos;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (tipos.count() == 0) {
                INICIALES.forEach(this::tipo);
                log.info("Tipos de personal iniciales creados: {}", INICIALES.size());
            }
            if (existeColumnaVieja()) migrarColumnaVieja();
        } catch (Exception e) {
            // No impide arrancar: el panel sigue funcionando y se reintenta en el próximo arranque
            log.error("Migración de tipos de personal falló: {}", e.getMessage());
        }
    }

    private boolean existeColumnaVieja() {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_name = 'personal' AND column_name = 'tipo_personal'
                  AND table_schema = current_schema()""", Integer.class);
        return n != null && n > 0;
    }

    private void migrarColumnaVieja() {
        // Primero se quita la obligatoriedad: los trabajadores nuevos ya no llenan la columna vieja
        jdbc.execute("ALTER TABLE personal ALTER COLUMN tipo_personal DROP NOT NULL");
        List<String> valores = jdbc.queryForList("""
                SELECT DISTINCT tipo_personal FROM personal
                WHERE tipo_personal IS NOT NULL AND tipo_personal_id IS NULL""", String.class);
        int enlazados = 0;
        for (String valor : valores) {
            if (valor.isBlank()) continue;
            TipoPersonal t = tipo(TipoPersonalService.nombreLegible(valor));
            enlazados += jdbc.update(
                    "UPDATE personal SET tipo_personal_id = ? WHERE tipo_personal = ? AND tipo_personal_id IS NULL",
                    t.getId(), valor);
        }
        if (enlazados > 0) log.info("Tipos de personal migrados al catálogo: {} trabajador(es)", enlazados);
    }

    private TipoPersonal tipo(String nombre) {
        return tipos.findByNombreIgnoreCase(nombre).orElseGet(() -> tipos.save(new TipoPersonal(nombre)));
    }
}
