package com.festival.application.dto.personal;

import com.festival.entity.TipoDocumento;
import com.festival.entity.TipoPersonal;
import lombok.Data;

import java.time.LocalDate;

@Data
public class PersonalResponseDTO {
    private Long id;
    private String primerNombre;
    private String segundoNombre;
    private String primerApellido;
    private String segundoApellido;
    private String nombreCompleto;
    private TipoDocumento tipoDocumento;
    private String numeroDocumento;

    // Contacto
    private String email;
    private String telefono;
    private LocalDate fechaNacimiento;
    private String direccion;
    private String arl;

    // Datos bancarios
    private Long bancoId;
    private String bancoNombre;
    private Long tipoCuentaBancariaId;
    private String tipoCuentaBancariaNombre;
    private String numeroCuenta;

    // Clasificación
    private TipoPersonal tipoPersonal;
    private Long cargoId;
    private String cargoNombre;
    /** Perfil de acceso al panel (solo lectura aquí; se asigna en Configuración → Permisos). */
    private String perfilAccesoNombre;

    // Ubicación en la operación
    private Long plantaId;
    private String plantaNombre;
    private Long areaId;
    private String areaNombre;
    private Long turnoId;
    private String turnoNombre;

    // Dotación
    private String tallaCamisa;
    private String tallaPantalon;
    private String tallaCalzado;

    // Acreditación
    private String codigoQr;

    /**
     * Estado activo = documentosCompletos.
     * Un personal solo puede trabajar si todos sus docs mínimos están VERIFICADOS.
     */
    private boolean activo;

    private boolean documentosCompletos;

    // Credenciales
    private String usuarioEmail;

    // Registro facial: SIN_REGISTRO, REGISTRADO, NO_AUTORIZA o REVOCADO
    private String biometria;
}
