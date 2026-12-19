package com.festival.application.usecase.biometria;

import com.festival.application.dto.biometria.AutorizacionTextoDTO;
import com.festival.application.dto.biometria.BiometriaDetalleDTO;
import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.entity.Usuario;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Registro facial (enrolamiento) de los trabajadores y su autorización de datos. */
public interface BiometriaUseCase {

    // ─── Encargada de planta (app) ───
    AutorizacionTextoDTO textoAutorizacion(Usuario encargada, Long plantaId, Long personalId);

    /** Registra la autorización firmada y las fotos de referencia (reemplaza un registro anterior). */
    EstadoBiometria registrar(Usuario encargada, Long plantaId, Long personalId, MultipartFile firma, List<MultipartFile> fotos);

    EstadoBiometria registrarNoAutoriza(Usuario encargada, Long plantaId, Long personalId, String observacion);

    // ─── Administración ───
    BiometriaDetalleDTO detalle(Long personalId);

    /** El trabajador revoca su autorización: se borran sus fotos de referencia. */
    BiometriaDetalleDTO revocar(Long personalId, String motivo, Usuario administrador);

    // ─── Consultas internas ───
    Map<Long, EstadoBiometria> estados(Collection<Long> personalIds);
}
