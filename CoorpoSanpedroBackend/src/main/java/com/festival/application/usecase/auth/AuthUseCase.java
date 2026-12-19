package com.festival.application.usecase.auth;

import com.festival.application.dto.auth.AuthRequestDTO;
import com.festival.application.dto.auth.AuthResponseDTO;

public interface AuthUseCase {
    AuthResponseDTO authenticate(AuthRequestDTO request);

    /** Con un token del panel todavía vigente entrega uno nuevo (sesión deslizante). */
    AuthResponseDTO renovar(com.festival.entity.Usuario usuario);
}
