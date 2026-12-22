package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Entidad central de Personal.
 * Incluye datos de identidad, datos de contacto, datos bancarios,
 * clasificación por TipoPersonal y Cargo (Rol), y vínculo 1:1 con Usuario.
 */
@Entity
@Table(name = "personal")
@Getter
@Setter
@NoArgsConstructor
public class Personal extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // ─── Datos de Identidad ───────────────────────────────
    @Column(name = "primer_nombre", nullable = false, length = 100)
    private String primerNombre;

    @Column(name = "segundo_nombre", length = 100)
    private String segundoNombre;

    @Column(name = "primer_apellido", nullable = false, length = 100)
    private String primerApellido;

    @Column(name = "segundo_apellido", length = 100)
    private String segundoApellido;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 50)
    private TipoDocumento tipoDocumento;

    @Column(name = "numero_documento", nullable = false, unique = true, length = 50)
    private String numeroDocumento;

    // ─── Datos de Contacto ────────────────────────────────
    @Column(name = "email", length = 150)
    private String email;

    @Column(name = "telefono", length = 20)
    private String telefono;

    @Column(name = "fecha_nacimiento")
    private LocalDate fechaNacimiento;

    @Column(name = "direccion", length = 255)
    private String direccion;

    /**
     * Nombre de la ARL (Administradora de Riesgos Laborales) a la que está afiliado.
     * Aplica para todo tipo de personal.
     */
    @Column(name = "arl", length = 150)
    private String arl;

    // ─── Datos Bancarios ──────────────────────────────────
    /**
     * Banco donde el personal tiene su cuenta. Relación con tabla bancos.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "banco_id")
    private Banco banco;

    /**
     * Tipo de cuenta bancaria. Relación con tabla tipos_cuenta_bancaria.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tipo_cuenta_bancaria_id")
    private TipoCuentaBancaria tipoCuentaBancaria;

    @Column(name = "numero_cuenta", length = 50)
    private String numeroCuenta;

    // ─── Clasificación Organizacional ─────────────────────
    /** Catálogo configurable (Configuración → Tipos de personal). Obligatorio al crear o editar. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tipo_personal_id")
    private TipoPersonal tipoPersonal;

    /**
     * Cargo dentro del sector (dinámico, manejado con la tabla de roles).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cargo_id")
    private Rol cargo;

    // ─── Ubicación en la operación ────────────────────────
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "planta_id")
    private Planta planta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "area_id")
    private Area area;

    /** Opcional: sin turno se registran horas pero no se calculan retardos. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "turno_id")
    private Turno turno;

    // ─── Dotación ─────────────────────────────────────────
    @Column(name = "talla_camisa", length = 10)
    private String tallaCamisa;

    @Column(name = "talla_pantalon", length = 10)
    private String tallaPantalon;

    @Column(name = "talla_calzado", length = 10)
    private String tallaCalzado;

    // ─── Acreditación ─────────────────────────────────────
    @Column(name = "codigo_qr", unique = true, length = 200)
    private String codigoQr;

    /**
     * Foto de perfil del personal codificada en Base64.
     * Se actualiza automáticamente al subir el documento FOTO_PERFIL.
     */
    @Column(name = "foto_perfil", columnDefinition = "TEXT")
    private String fotoPerfil;

    /**
     * El estado activo se calcula en base a si tiene todos los documentos mínimos verificados.
     * No se almacena en DB, se computa en el DTO.
     */
    @Transient
    private boolean activo;

    /**
     * Credenciales de acceso al sistema (relación 1:1).
     */
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "usuario_id", unique = true)
    private Usuario usuario;

    // ─── Helpers ──────────────────────────────────────────
    // ─── Pago (lo administra el módulo Nómina; no se expone en la ficha) ───

    /** Salario mensual, por día o por hora. Null = aún sin forma de pago (no entra a la nómina). */
    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pago_nomina", length = 10)
    private FormaPagoNomina formaPagoNomina;

    /** Salario mensual o tarifa (por día o por hora) según la forma de pago, en pesos. */
    @Column(name = "valor_pago", precision = 15, scale = 0)
    private java.math.BigDecimal valorPago;

    /** Valor propio de la hora extra (solo por día u hora). Null = se calcula con los recargos de ley. */
    @Column(name = "valor_hora_extra", precision = 15, scale = 0)
    private java.math.BigDecimal valorHoraExtra;

    public String getNombreCompleto() {
        String sn = (segundoNombre != null && !segundoNombre.isBlank()) ? " " + segundoNombre : "";
        String sa = (segundoApellido != null && !segundoApellido.isBlank()) ? " " + segundoApellido : "";
        return primerNombre + sn + " " + primerApellido + sa;
    }
}
