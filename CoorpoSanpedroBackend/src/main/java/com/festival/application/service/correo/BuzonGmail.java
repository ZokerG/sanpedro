package com.festival.application.service.correo;

import java.util.List;

/** Acceso de solo lectura al buzón conectado. Toda operación puede lanzar {@link PermisoRevocadoException}. */
public interface BuzonGmail {

    record PerfilGmail(String correo, String historyId) {}

    record CambiosGmail(List<String> mensajesNuevos, String historyId) {}

    PerfilGmail perfil();

    /** Ids de mensajes agregados desde {@code historyId}; lanza {@link HistorialVencidoException} si ya no existe. */
    CambiosGmail cambiosDesde(String historyId);

    CorreoEntrante mensaje(String gmailId);

    /** El mensaje completo en formato RFC 822 (.eml). */
    byte[] crudo(String gmailId);

    byte[] adjunto(String gmailId, String attachmentId);
}
