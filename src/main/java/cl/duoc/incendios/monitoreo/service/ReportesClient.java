package cl.duoc.incendios.monitoreo.service;

import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Cliente de ms-reportes. Reenvia el Authorization recibido. */
@Component
public class ReportesClient {

    private final RestClient restClient;

    public ReportesClient(@Qualifier("reportesRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /** PUT /api/reportes/{id}/estado con CONFIRMADO o DESCARTADO. */
    public void cambiarEstado(Long reporteId, String estado, String authorization) {
        RemotoSupport.ejecutar("ms-reportes", () -> {
            restClient.put()
                    .uri("/api/reportes/{id}/estado", reporteId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("estado", estado))
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }
}
