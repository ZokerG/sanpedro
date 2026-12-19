package com.festival.application.usecase.auth;

import com.festival.application.dto.auth.AppLoginRequestDTO;
import com.festival.application.dto.auth.AppLoginResponseDTO;
import com.festival.application.dto.auth.CambiarPasswordRequestDTO;
import com.festival.entity.Usuario;

public interface AppAuthUseCase {
    AppLoginResponseDTO login(AppLoginRequestDTO request);
    void cambiarPassword(Usuario usuario, CambiarPasswordRequestDTO request);
}
