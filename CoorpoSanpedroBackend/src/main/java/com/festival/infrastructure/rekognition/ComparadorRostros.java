package com.festival.infrastructure.rekognition;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.rekognition.model.*;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * Compara rostros con AWS Rekognition (CompareFaces).
 * Apagado por defecto: se activa con REKOGNITION_ENABLED=true y las llaves de un usuario IAM.
 */
@Slf4j
@Component
public class ComparadorRostros {

    /** La foto de la marcación no tiene un rostro reconocible o el formato no sirve: no tiene sentido reintentar. */
    public static class FotoNoComparable extends RuntimeException {
        public FotoNoComparable(String mensaje) { super(mensaje); }
    }

    /** Llaves inválidas, sin permisos o región incorrecta: hay que corregir la configuración. */
    public static class ConfiguracionInvalida extends RuntimeException {
        public ConfiguracionInvalida(String mensaje, Throwable causa) { super(mensaje, causa); }
    }

    private final boolean habilitado;
    private final double umbral;
    private final RekognitionClient cliente;

    public ComparadorRostros(
            @Value("${app.rekognition.habilitado:${REKOGNITION_ENABLED:false}}") boolean habilitado,
            @Value("${app.rekognition.region:${REKOGNITION_REGION:us-east-1}}") String region,
            @Value("${app.rekognition.access-key:${REKOGNITION_ACCESS_KEY_ID:}}") String accessKey,
            @Value("${app.rekognition.secret-key:${REKOGNITION_SECRET_ACCESS_KEY:}}") String secretKey,
            @Value("${app.rekognition.umbral:${REKOGNITION_UMBRAL:90}}") double umbral) {
        this.habilitado = habilitado;
        this.umbral = umbral;
        region = limpiar(region);
        accessKey = limpiar(accessKey);
        secretKey = limpiar(secretKey);
        if (!habilitado) {
            this.cliente = null;
            log.info("Verificación facial apagada (REKOGNITION_ENABLED=false): las marcaciones quedan pendientes");
            return;
        }
        // Sin llaves explícitas se usan las del entorno (variables AWS_* o el rol del servidor)
        AwsCredentialsProvider credenciales = accessKey.isBlank() || secretKey.isBlank()
                ? DefaultCredentialsProvider.create()
                : StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        this.cliente = RekognitionClient.builder()
                .region(Region.of(region))
                .credentialsProvider(credenciales)
                // La encargada espera la respuesta al marcar: no se deja colgada si AWS tarda
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                        .apiCallAttemptTimeout(Duration.ofSeconds(6))
                        .apiCallTimeout(Duration.ofSeconds(12))
                        .build())
                .build();
        log.info("Verificación facial activa: región {}, umbral {}%", region, umbral);
    }

    /** Quita espacios y comillas que suelen quedar al copiar los valores en un archivo .env. */
    static String limpiar(String valor) {
        if (valor == null) return "";
        String v = valor.trim();
        if (v.length() >= 2 && (v.startsWith("\"") && v.endsWith("\"") || v.startsWith("'") && v.endsWith("'"))) {
            v = v.substring(1, v.length() - 1).trim();
        }
        return v;
    }

    public boolean habilitado() { return habilitado; }

    public double umbral() { return umbral; }

    /**
     * Similitud (0-100) entre el rostro de la captura y la referencia más parecida.
     * Se detiene en cuanto una referencia supera el umbral (cada comparación se cobra).
     */
    public double similitudMaxima(byte[] captura, List<Supplier<byte[]>> referencias) {
        if (cliente == null) throw new IllegalStateException("La verificación facial está apagada.");
        double mejor = 0;
        for (Supplier<byte[]> referencia : referencias) {
            // Cada referencia se descarga solo si la anterior no alcanzó el umbral
            mejor = Math.max(mejor, comparar(captura, referencia.get()));
            if (mejor >= umbral) break;
        }
        return mejor;
    }

    private double comparar(byte[] captura, byte[] referencia) {
        long inicio = System.currentTimeMillis();
        try {
            CompareFacesResponse r = cliente.compareFaces(CompareFacesRequest.builder()
                    .sourceImage(Image.builder().bytes(SdkBytes.fromByteArray(captura)).build())
                    .targetImage(Image.builder().bytes(SdkBytes.fromByteArray(referencia)).build())
                    .similarityThreshold(0f) // queremos el valor aunque sea bajo
                    .build());
            double similitud = r.faceMatches().stream()
                    .mapToDouble(m -> m.similarity() != null ? m.similarity() : 0)
                    .max().orElse(0);
            log.debug("Rekognition CompareFaces: similitud {}% en {} ms (rostros sin coincidencia: {})",
                    Math.round(similitud * 10) / 10.0, System.currentTimeMillis() - inicio, r.unmatchedFaces().size());
            return similitud;
        } catch (RekognitionException e) {
            // El mensaje de AWS explica el motivo (p. ej. qué permiso falta); no incluye llaves
            log.warn("Rekognition respondió {} {} en {} ms: {}", e.statusCode(),
                    e.awsErrorDetails() != null ? e.awsErrorDetails().errorCode() : "", System.currentTimeMillis() - inicio,
                    e.awsErrorDetails() != null ? e.awsErrorDetails().errorMessage() : e.getMessage());
            throw traducir(e);
        } catch (SdkClientException e) {
            String msg = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
            if (msg.contains("credentials")) {
                throw new ConfiguracionInvalida("No hay llaves de AWS configuradas para la verificación facial.", e);
            }
            throw e; // sin conexión con AWS: se reintenta después
        }
    }

    /** Clasifica los errores de AWS: foto inválida, configuración incorrecta o falla temporal. */
    private RuntimeException traducir(RekognitionException e) {
        if (e instanceof InvalidParameterException) {
            // CompareFaces responde así cuando la foto de origen no tiene rostro
            return new FotoNoComparable("No se encontró un rostro claro en la foto de la marcación.");
        }
        if (e instanceof InvalidImageFormatException || e instanceof ImageTooLargeException) {
            return new FotoNoComparable("La foto no tiene un formato o tamaño que se pueda comparar.");
        }
        if (e instanceof ProvisionedThroughputExceededException || e instanceof ThrottlingException) {
            return e; // límite de solicitudes por segundo: se reintenta después
        }
        if (e instanceof AccessDeniedException) {
            return new ConfiguracionInvalida("AWS rechazó el acceso: revisa los permisos del usuario IAM.", e);
        }
        int status = e.statusCode();
        if (status == 400 || status == 401 || status == 403) {
            String codigo = e.awsErrorDetails() != null ? e.awsErrorDetails().errorCode() : String.valueOf(status);
            return new ConfiguracionInvalida("AWS rechazó la solicitud (" + codigo + "): revisa llaves y región.", e);
        }
        return e; // error del servicio (5xx): se reintenta después
    }

    @PreDestroy
    void cerrar() {
        if (cliente != null) cliente.close();
    }
}
