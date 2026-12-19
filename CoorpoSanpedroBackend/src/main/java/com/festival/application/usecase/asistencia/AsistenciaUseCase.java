package com.festival.application.usecase.asistencia;

import com.festival.application.dto.asistencia.*;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.entity.Usuario;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface AsistenciaUseCase {

    // ─── Encargada de planta (app) ───
    /** Plantas activas a cargo de la encargada, con sus conteos del día. */
    List<PlantaEncargadaResumenDTO> misPlantas(Usuario encargada);

    PlantaEncargadaDTO obtenerPlantaEncargada(Usuario encargada, Long plantaId);

    /**
     * Registra la entrada de un trabajador de la planta de la encargada, con su foto.
     * {@code claveIdempotencia} evita duplicados si el celular reintenta el envío;
     * {@code capturadoEn} es la hora en que se tomó la foto (si no hubo señal, llega después).
     */
    AsistenciaDTO marcarEntrada(Usuario encargada, Long plantaId, UbicacionCelular ubicacion,
                                Long personalId, MultipartFile foto,
                                String claveIdempotencia, LocalDateTime capturadoEn);

    /** Registro ya guardado con esa clave (dos envíos simultáneos de la misma marcación). */
    java.util.Optional<AsistenciaDTO> buscarPorClave(String claveIdempotencia);

    AsistenciaDTO marcarSalida(Usuario encargada, Long plantaId, UbicacionCelular ubicacion,
                               Long personalId, MultipartFile foto,
                               String claveIdempotencia, LocalDateTime capturadoEn);

    // ─── Administración ───
    AsistenciaDiaDTO obtenerDia(LocalDate fecha, Long plantaId);
    List<ReporteAsistenciaDTO> obtenerReporte(LocalDate desde, LocalDate hasta, Long plantaId);
    AsistenciaDTO corregir(Long asistenciaId, CorreccionAsistenciaDTO dto, Usuario administrador);

    /** Cierra turnos que quedaron abiertos (no se marcó salida). Devuelve cuántos cerró. */
    int cerrarTurnosAbandonados();
}
