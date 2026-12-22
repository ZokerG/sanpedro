package com.festival.application.dto.personal;

import com.festival.entity.TipoDocumento;
import lombok.Data;

import java.time.LocalDate;

/**
 * DTO completo de perfil para la app móvil.
 * Incluye foto de perfil en base64 y todos los datos visibles por el personal.
 * Solo se usa en GET /api/personal/{id}/perfil — no en listados.
 */
@Data
public class PerfilResponseDTO {

    private Long id;
    private String nombreCompleto;
    private TipoDocumento tipoDocumento;
    private String numeroDocumento;

    // Contacto
    private String email;
    private String telefono;
    private LocalDate fechaNacimiento;
    private String direccion;
    private String arl;

    // Laboral
    /** Nombre del tipo de personal (del catálogo). */
    private String tipoPersonal;
    private String cargoNombre;
    private String plantaNombre;
    private String areaNombre;
    private String turnoNombre;
    private String turnoHorario;
    private String codigoQr;

    // Dotación
    private String tallaCamisa;
    private String tallaPantalon;
    private String tallaCalzado;
    private boolean activo;

    // Bancario
    private String bancoNombre;
    private String tipoCuentaBancariaNombre;
    private String numeroCuenta;

    /**
     * Foto de perfil codificada en Base64 con prefijo data URI.
     * Ejemplo: "data:image/jpeg;base64,/9j/4AAQ..."
     * Null si no se ha subido foto.
     */
    private String fotoPerfil;
}
