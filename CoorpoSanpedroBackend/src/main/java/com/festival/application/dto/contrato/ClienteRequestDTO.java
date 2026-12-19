package com.festival.application.dto.contrato;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public record ClienteRequestDTO(
        @NotBlank(message = "El nombre de la empresa es obligatorio")
        String nombre,
        String nit,
        String contactoNombre,
        @Email(message = "El correo de contacto no es válido")
        String contactoEmail,
        String contactoTelefono,
        @Email(message = "El correo de facturación no es válido")
        String correoFacturacion,
        /** Dominios de correo adicionales, separados por coma. */
        @Size(max = 500, message = "Los dominios admiten máximo 500 caracteres")
        String dominiosCorreo,
        /** Patrón (expresión regular) de la referencia en el asunto, p. ej. SCN\\s*\\d+ */
        @Size(max = 200, message = "El patrón admite máximo 200 caracteres")
        String patronReferencia
) {}
