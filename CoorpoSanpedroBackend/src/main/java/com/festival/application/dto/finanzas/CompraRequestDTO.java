package com.festival.application.dto.finanzas;

import com.festival.entity.FormaPago;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CompraRequestDTO(
        @NotNull(message = "Indica la fecha de la compra.") LocalDate fechaCompra,
        @NotNull(message = "Elige el proveedor.") Long proveedorId,
        Long plantaId,
        @NotNull(message = "Elige la categoría.") Long categoriaId,
        @NotBlank(message = "Describe la compra.") @Size(max = 300, message = "La descripción no puede tener más de 300 caracteres.") String descripcion,
        @Size(max = 60) String numeroFactura,
        /** Valor de la factura con tarifa única. Se ignora si hay tramosIva. */
        @PositiveOrZero(message = "El valor no puede ser negativo.") BigDecimal valor,
        /** true: el valor ya incluye el IVA; false: el valor es la base. */
        boolean ivaIncluido,
        @DecimalMin(value = "0", message = "El IVA debe estar entre 0 % y 100 %.")
        @DecimalMax(value = "100", message = "El IVA debe estar entre 0 % y 100 %.")
        @Digits(integer = 3, fraction = 2, message = "El IVA admite hasta 2 decimales.") BigDecimal ivaPorcentaje,
        /** Facturas con varias tarifas: base y porcentaje de cada una. */
        @Valid @Size(max = 10, message = "Máximo 10 tarifas por compra.") List<TramoIvaDTO> tramosIva,
        @DecimalMin(value = "0", message = "La retención debe estar entre 0 % y 100 %.")
        @DecimalMax(value = "100", message = "La retención debe estar entre 0 % y 100 %.")
        @Digits(integer = 3, fraction = 2, message = "La retención admite hasta 2 decimales.") BigDecimal retencionPorcentaje,
        LocalDate fechaVencimiento,
        @NotNull(message = "Elige la forma de pago.") FormaPago formaPago
) {}
