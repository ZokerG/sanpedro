package com.festival.infrastructure.ia;

import com.festival.application.service.correo.ClasificacionCorreo;
import com.festival.application.service.correo.Clasificador;
import com.festival.application.service.correo.Coincidencia;
import com.festival.application.service.correo.CorreoEntrante;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Optional;

/** Clasificación de intención con Jev (TypeSafe) por la Decisions API de OpenRouter. */
@Slf4j
@Component
public class JevCliente implements Clasificador {

    static final String URL = "https://openrouter.ai/api/v1/decisions";

    private final String apiKey;
    private final String modelo;
    private final RestClient http;

    public JevCliente(@Value("${app.ia.openrouter.api-key:}") String apiKey,
                      @Value("${app.ia.jev.modelo:~typesafe/jev-latest}") String modelo) {
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.modelo = modelo == null || modelo.isBlank() ? "~typesafe/jev-latest" : modelo.strip();
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(15_000);
        this.http = RestClient.builder().requestFactory(f).build();
    }

    @Override
    public boolean configurado() {
        return !apiKey.isEmpty();
    }

    @Override
    public Optional<ClasificacionCorreo> clasificar(CorreoEntrante c, Coincidencia m) {
        if (!configurado()) return Optional.empty();
        try {
            String cuerpo = http.post().uri(URL)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("X-Title", "Orbytek Operativo")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(JevPeticion.construir(c, m, modelo))
                    .retrieve()
                    .body(String.class);
            Optional<ClasificacionCorreo> r = JevRespuesta.parse(cuerpo);
            if (r.isEmpty()) log.warn("Jev respondió sin una intención válida");
            return r;
        } catch (RestClientResponseException e) {
            log.warn("Jev rechazó la petición: HTTP {}", e.getStatusCode().value());
        } catch (Exception e) {
            log.warn("No se pudo consultar Jev: {}", Causas.resumen(e));
        }
        return Optional.empty();
    }
}
