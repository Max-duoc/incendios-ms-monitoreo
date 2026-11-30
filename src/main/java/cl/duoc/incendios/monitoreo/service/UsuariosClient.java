package cl.duoc.incendios.monitoreo.service;

import cl.duoc.incendios.monitoreo.dto.BrigadaResponse;
import cl.duoc.incendios.monitoreo.dto.UsuarioMeResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Cliente de ms-usuarios. Reenvia el Authorization recibido. */
@Component
public class UsuariosClient {

    private final RestClient restClient;

    public UsuariosClient(@Qualifier("usuariosRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public BrigadaResponse obtenerBrigada(Long brigadaId, String authorization) {
        return RemotoSupport.ejecutar("ms-usuarios", () -> restClient.get()
                .uri("/api/brigadas/{id}", brigadaId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .body(BrigadaResponse.class));
    }

    public UsuarioMeResponse obtenerMe(String authorization) {
        return RemotoSupport.ejecutar("ms-usuarios", () -> restClient.get()
                .uri("/api/usuarios/me")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .body(UsuarioMeResponse.class));
    }
}
