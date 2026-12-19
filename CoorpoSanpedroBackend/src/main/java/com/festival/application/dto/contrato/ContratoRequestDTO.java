package com.festival.application.dto.contrato;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Datos del contrato: al registrar la solicitud (sin orden de compra) o al editar. */
public record ContratoRequestDTO(
        @NotNull(message = "El cliente es obligatorio")
        Long clienteId,
        /** N.° de solicitud del cliente (p. ej. SCN 5540). */
        @Size(max = 100, message = "El número de solicitud admite máximo 100 caracteres")
        String referenciaCliente,
        @NotBlank(message = "El nombre del servicio es obligatorio")
        String titulo,
        String descripcion,
        String responsable,
        LocalDate fechaSolicitud,
        /** Fecha de entrega pactada. */
        LocalDate fechaFinEstimada,
        Long plantaId,
        // ─── Orden de compra (solo al editar; al crear normalmente aún no existe) ───
        @Size(max = 50, message = "El número de orden de compra admite máximo 50 caracteres")
        String numeroOrdenCompra,
        LocalDate fechaOrden,
        String sitioEntrega,
        String solicitadoPor,
        String comprador,
        String centroCosto
) {}
