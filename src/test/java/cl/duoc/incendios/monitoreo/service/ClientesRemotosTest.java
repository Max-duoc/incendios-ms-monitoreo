package cl.duoc.incendios.monitoreo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import cl.duoc.incendios.monitoreo.exception.ApiException;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Traduccion de errores remotos (sin red): 404->404, 409->409, 401/403->403, caido/5xx->503. */
class ClientesRemotosTest {

    MockRestServiceServer servidor;
    ReportesClient reportes;
    UsuariosClient usuarios;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        RestClient rc = builder.baseUrl("http://remoto").build();
        reportes = new ReportesClient(rc);
        usuarios = new UsuariosClient(rc);
    }

    private void reportesResponde(org.springframework.test.web.client.ResponseCreator respuesta) {
        servidor.expect(requestTo("http://remoto/api/reportes/9/estado"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(header("Authorization", "Bearer t"))
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andRespond(respuesta);
    }

    private void assertEstado(HttpStatus esperado) {
        assertThatThrownBy(() -> reportes.cambiarEstado(9L, "CONFIRMADO", "Bearer t"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(esperado));
    }

    @Test
    void reenviaAuthorizationYEnviaElEstado() {
        reportesResponde(withSuccess());
        reportes.cambiarEstado(9L, "CONFIRMADO", "Bearer t");
        servidor.verify();
    }

    @Test
    void remoto404Es404() {
        reportesResponde(withStatus(HttpStatus.NOT_FOUND));
        assertEstado(HttpStatus.NOT_FOUND);
    }

    @Test
    void remoto409Es409() {
        reportesResponde(withStatus(HttpStatus.CONFLICT));
        assertEstado(HttpStatus.CONFLICT);
    }

    @Test
    void remoto401Es403() {
        reportesResponde(withStatus(HttpStatus.UNAUTHORIZED));
        assertEstado(HttpStatus.FORBIDDEN);
    }

    @Test
    void remoto403Es403() {
        reportesResponde(withStatus(HttpStatus.FORBIDDEN));
        assertEstado(HttpStatus.FORBIDDEN);
    }

    @Test
    void remoto500Es503() {
        reportesResponde(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertEstado(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void servicioCaidoEs503() {
        reportesResponde(request -> {
            throw new IOException("connection refused");
        });
        assertEstado(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void usuariosLeeBrigadaYMe() {
        servidor.expect(requestTo("http://remoto/api/brigadas/3")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":3,\"nombre\":\"B3\",\"zona\":\"Norte\",\"activa\":true,\"extra\":1}",
                        MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://remoto/api/usuarios/me"))
                .andRespond(withSuccess("{\"id\":7,\"nombre\":\"Bri\",\"email\":\"b@x.cl\",\"rol\":\"BRIGADISTA\",\"brigadaId\":3}",
                        MediaType.APPLICATION_JSON));
        assertThat(usuarios.obtenerBrigada(3L, "Bearer t").activa()).isTrue();
        assertThat(usuarios.obtenerMe("Bearer t").brigadaId()).isEqualTo(3L);
    }

    @Test
    void usuariosCaidoEs503() {
        servidor.expect(requestTo("http://remoto/api/usuarios/me")).andRespond(request -> {
            throw new IOException("timeout");
        });
        assertThatThrownBy(() -> usuarios.obtenerMe("Bearer t"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
