package com.festival.application.service.asistencia;

import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import com.festival.infrastructure.persistence.repository.AusenciaRepository;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.security.AccesoEncargada;

import java.time.Clock;

import static org.mockito.Mockito.mock;

/** Arma el servicio de asistencia con dependencias simuladas (en un solo lugar para todas las pruebas). */
final class ServiciosDePrueba {
    private ServiciosDePrueba() {
    }

    /** Programación sin asignaciones: todos en su planta fija. */
    static com.festival.application.service.programacion.ProgramacionService programacion(Clock clock) {
        return new com.festival.application.service.programacion.ProgramacionService(
                mock(com.festival.infrastructure.persistence.repository.AsignacionRepository.class),
                mock(PersonalRepository.class),
                mock(com.festival.infrastructure.persistence.repository.PlantaRepository.class),
                mock(com.festival.infrastructure.persistence.repository.TurnoRepository.class), clock);
    }

    static AsistenciaServiceImpl asistencia(AsistenciaRepository repo, Clock clock) {
        return new AsistenciaServiceImpl(repo, mock(MarcacionAsistenciaRepository.class), mock(PersonalRepository.class),
                mock(AccesoEncargada.class), mock(BiometriaUseCase.class), mock(VerificacionUseCase.class),
                mock(S3StorageService.class), mock(AusenciaRepository.class), clock, programacion(clock));
    }
}
