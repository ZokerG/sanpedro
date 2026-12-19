package com.festival.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Hora oficial de la operación. Los servidores (p. ej. Railway) corren en UTC, pero los
 * turnos se definen en hora local: toda hora de asistencia se toma de este Clock.
 */
@Configuration
@EnableScheduling
public class TiempoConfig {

    @Bean
    public Clock clock(@Value("${app.zona-horaria:America/Bogota}") String zonaHoraria) {
        return Clock.system(ZoneId.of(zonaHoraria));
    }
}
