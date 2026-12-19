package com.festival.infrastructure.correo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.service.correo.*;
import com.festival.entity.ConexionCorreo;
import com.festival.infrastructure.persistence.repository.ConexionCorreoRepository;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

/** Lectura del buzón con la Gmail API REST (permiso gmail.readonly). */
@Component
public class GmailRestBuzon implements BuzonGmail {

    private static final String BASE = "https://gmail.googleapis.com/gmail/v1/users/me";
    private static final Set<String> OMITIR = Set.of("DRAFT", "SPAM", "TRASH");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final GmailProperties props;
    private final GmailOAuth oauth;
    private final ConexionCorreoRepository conexiones;
    private final Clock clock;
    private final RestClient http = RestClient.create();
    private Map<String, String> etiquetas = Map.of();
    private Instant etiquetasHasta = Instant.EPOCH;

    public GmailRestBuzon(GmailProperties props, GmailOAuth oauth, ConexionCorreoRepository conexiones, Clock clock) {
        this.props = props;
        this.oauth = oauth;
        this.conexiones = conexiones;
        this.clock = clock;
    }

    @Override
    public PerfilGmail perfil() {
        return perfilCon(refreshToken());
    }

    /** Perfil con un refresh token recién obtenido (antes de guardar la conexión). */
    public PerfilGmail perfilCon(String refreshToken) {
        JsonNode p = get(refreshToken, BASE + "/profile");
        return new PerfilGmail(p.path("emailAddress").asText().toLowerCase(Locale.ROOT), p.path("historyId").asText());
    }

    @Override
    public CambiosGmail cambiosDesde(String historyId) {
        String token = refreshToken();
        List<String> ids = new ArrayList<>();
        String ultimo = historyId;
        String pagina = null;
        do {
            String url = BASE + "/history?historyTypes=messageAdded&maxResults=500&startHistoryId=" + historyId
                    + (pagina != null ? "&pageToken=" + pagina : "");
            JsonNode r;
            try {
                r = get(token, url);
            } catch (HttpClientErrorException.NotFound e) {
                throw new HistorialVencidoException();
            }
            for (JsonNode h : r.path("history")) {
                for (JsonNode a : h.path("messagesAdded")) {
                    JsonNode msg = a.path("message");
                    boolean omitir = false;
                    for (JsonNode l : msg.path("labelIds")) omitir |= OMITIR.contains(l.asText());
                    String id = msg.path("id").asText(null);
                    if (!omitir && id != null && !ids.contains(id)) ids.add(id);
                }
            }
            if (r.hasNonNull("historyId")) ultimo = r.path("historyId").asText();
            pagina = r.path("nextPageToken").asText(null);
        } while (pagina != null);
        return new CambiosGmail(ids, ultimo);
    }

    @Override
    public CorreoEntrante mensaje(String gmailId) {
        String token = refreshToken();
        return GmailMensajeParser.parse(get(token, BASE + "/messages/" + gmailId + "?format=full"), etiquetas(token));
    }

    @Override
    public byte[] crudo(String gmailId) {
        JsonNode r = get(refreshToken(), BASE + "/messages/" + gmailId + "?format=raw");
        return Base64.getUrlDecoder().decode(r.path("raw").asText().replace("=", ""));
    }

    @Override
    public byte[] adjunto(String gmailId, String attachmentId) {
        JsonNode r = get(refreshToken(), BASE + "/messages/" + gmailId + "/attachments/" + attachmentId);
        return Base64.getUrlDecoder().decode(r.path("data").asText().replace("=", ""));
    }

    private synchronized Map<String, String> etiquetas(String token) {
        if (clock.instant().isAfter(etiquetasHasta)) {
            Map<String, String> m = new HashMap<>();
            for (JsonNode l : get(token, BASE + "/labels").path("labels")) {
                m.put(l.path("id").asText(), l.path("name").asText());
            }
            etiquetas = m;
            etiquetasHasta = clock.instant().plusSeconds(600);
        }
        return etiquetas;
    }

    private String refreshToken() {
        ConexionCorreo c = conexiones.findById(ConexionCorreo.ID)
                .orElseThrow(() -> new IllegalStateException("No hay un correo conectado."));
        CifradorTokens cifrador = props.cifrador()
                .orElseThrow(() -> new IllegalStateException("Falta la llave de cifrado del correo."));
        return cifrador.descifrar(c.getRefreshTokenCifrado());
    }

    /** GET autenticado; ante 401 pide un access token nuevo una vez y, si sigue fallando, el permiso se perdió. */
    private JsonNode get(String refreshToken, String url) {
        for (int intento = 0; intento < 2; intento++) {
            try {
                String body = http.get().uri(java.net.URI.create(url))
                        .header("Authorization", "Bearer " + oauth.accessToken(refreshToken))
                        .retrieve().body(String.class);
                return JSON.readTree(body == null ? "{}" : body);
            } catch (HttpClientErrorException e) {
                HttpStatusCode s = e.getStatusCode();
                if (s.value() == 401 && intento == 0) {
                    oauth.olvidarAccessToken();
                    continue;
                }
                if (s.value() == 401 || (s.value() == 403 && e.getResponseBodyAsString().contains("insufficient"))) {
                    throw new PermisoRevocadoException();
                }
                throw e;
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException("Respuesta inesperada de Gmail.");
            }
        }
        throw new PermisoRevocadoException();
    }
}
