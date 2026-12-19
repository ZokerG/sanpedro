package com.festival.application.dto.finanzas;

import com.festival.entity.Proveedor;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProveedorDTO(
        Long id,
        @NotBlank(message = "Escribe el nombre del proveedor.") @Size(max = 150) String nombre,
        @Size(max = 30) String nit,
        @Size(max = 30) String telefono,
        @Email(message = "El correo no es válido.") @Size(max = 150) String email,
        @Size(max = 100) String banco,
        @Size(max = 40) String numeroCuenta,
        Boolean activo
) {
    public static ProveedorDTO de(Proveedor p) {
        return new ProveedorDTO(p.getId(), p.getNombre(), p.getNit(), p.getTelefono(), p.getEmail(), p.getBanco(),
                p.getNumeroCuenta(), p.isActivo());
    }
}
