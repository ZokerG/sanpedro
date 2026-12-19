package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** El buzón de Gmail conectado (registro único). El refresh token se guarda cifrado. */
@Entity
@Table(name = "conexion_correo")
@Getter
@Setter
@NoArgsConstructor
public class ConexionCorreo extends BaseEntity {

    public static final Long ID = 1L;

    @Id
    private Long id = ID;

    @Column(nullable = false, length = 150)
    private String correo;

    @Column(name = "refresh_token_cifrado", nullable = false, columnDefinition = "TEXT")
    private String refreshTokenCifrado;

    @Column(name = "history_id", length = 40)
    private String historyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoConexionCorreo estado = EstadoConexionCorreo.CONECTADO;

    @Column(name = "conectado_por", length = 150)
    private String conectadoPor;

    @Column(name = "conectado_en")
    private LocalDateTime conectadoEn;

    @Column(name = "ultima_revision")
    private LocalDateTime ultimaRevision;

    @Column(name = "ultimo_error", length = 200)
    private String ultimoError;
}
