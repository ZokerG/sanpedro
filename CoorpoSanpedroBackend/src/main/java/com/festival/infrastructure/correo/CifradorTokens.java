package com.festival.infrastructure.correo;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Cifra el refresh token de Gmail antes de guardarlo (AES-256-GCM).
 * Formato: base64(IV de 12 bytes ‖ texto cifrado + tag de 128 bits).
 */
public class CifradorTokens {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec llave;

    public CifradorTokens(String llaveBase64) {
        if (!llaveValida(llaveBase64)) {
            throw new IllegalArgumentException("La llave de cifrado debe ser base64 de 32 bytes.");
        }
        this.llave = new SecretKeySpec(Base64.getDecoder().decode(llaveBase64.trim()), "AES");
    }

    public static boolean llaveValida(String llaveBase64) {
        if (llaveBase64 == null || llaveBase64.isBlank()) return false;
        try {
            return Base64.getDecoder().decode(llaveBase64.trim()).length == 32;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public String cifrar(String texto) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, llave, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cifrado = c.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el token.", e);
        }
    }

    public String descifrar(String base64) {
        try {
            byte[] todo = Base64.getDecoder().decode(base64);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, llave, new GCMParameterSpec(TAG_BITS, todo, 0, IV_BYTES));
            return new String(c.doFinal(todo, IV_BYTES, todo.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("No se pudo descifrar el token.");
        }
    }
}
