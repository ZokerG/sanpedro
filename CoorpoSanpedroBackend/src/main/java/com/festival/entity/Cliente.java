package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Empresa cliente que solicita servicios. */
@Entity
@Table(name = "clientes")
@Getter
@Setter
@NoArgsConstructor
public class Cliente extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 150)
    private String nombre;

    @Column(unique = true, length = 30)
    private String nit;

    @Column(name = "contacto_nombre", length = 150)
    private String contactoNombre;

    @Column(name = "contacto_email", length = 150)
    private String contactoEmail;

    @Column(name = "contacto_telefono", length = 30)
    private String contactoTelefono;

    /** Correo donde el cliente recibe las facturas electrónicas. */
    @Column(name = "correo_facturacion", length = 150)
    private String correoFacturacion;

    /** Dominios extra desde los que escribe el cliente, separados por coma (p. ej. "italcol.com.co"). */
    @Column(name = "dominios_correo", length = 500)
    private String dominiosCorreo;

    /** Expresión que identifica sus solicitudes en el asunto del correo (p. ej. "SCN\\s*\\d+"). */
    @Column(name = "patron_referencia", length = 200)
    private String patronReferencia;

    @Column(nullable = false)
    private boolean activo = true;
}
