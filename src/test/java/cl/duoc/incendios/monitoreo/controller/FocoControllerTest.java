package cl.duoc.incendios.monitoreo.controller;

import static cl.duoc.incendios.monitoreo.TokenTestUtil.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.duoc.incendios.monitoreo.TokenTestUtil;
import cl.duoc.incendios.monitoreo.dto.BrigadaResponse;
import cl.duoc.incendios.monitoreo.dto.UsuarioMeResponse;
import cl.duoc.incendios.monitoreo.exception.ApiException;
import cl.duoc.incendios.monitoreo.model.Asignacion;
import cl.duoc.incendios.monitoreo.model.EstadoFoco;
import cl.duoc.incendios.monitoreo.model.Foco;
import cl.duoc.incendios.monitoreo.repository.AsignacionRepository;
import cl.duoc.incendios.monitoreo.repository.FocoRepository;
import cl.duoc.incendios.monitoreo.service.ReportesClient;
import cl.duoc.incendios.monitoreo.service.UsuariosClient;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FocoControllerTest {

    @Autowired MockMvc mvc;
    @Autowired FocoRepository focos;
    @Autowired AsignacionRepository asignaciones;
    @MockitoBean ReportesClient reportes;
    @MockitoBean UsuariosClient usuarios;

    private static long reporteSeq = 1000;

    @BeforeEach
    void limpiar() {
        asignaciones.deleteAll();
        focos.deleteAll();
    }

    private Foco foco(EstadoFoco estado) {
        Foco f = new Foco(++reporteSeq, -33.4, -70.6, "humo");
        f.setEstado(estado);
        return focos.save(f);
    }

    private void brigada(long id, boolean activa) {
        when(usuarios.obtenerBrigada(eq(id), any())).thenReturn(new BrigadaResponse(id, "B" + id, "Zona", activa));
    }

    // ---------- seguridad / comunes

    @Test
    void sinTokenDevuelve401Json() throws Exception {
        mvc.perform(get("/api/focos"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void tokenExpiradoOEmisorIncorrectoDevuelve401() throws Exception {
        String expirado = TokenTestUtil.token("OPERADOR", "ms-usuarios", Instant.now().minusSeconds(120));
        String otroEmisor = TokenTestUtil.token("OPERADOR", "otro", Instant.now().plusSeconds(600));
        mvc.perform(get("/api/focos").header("Authorization", "Bearer " + expirado)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/focos").header("Authorization", "Bearer " + otroEmisor)).andExpect(status().isUnauthorized());
    }

    @Test
    void ciudadanoNoPuedeListarDevuelve403Json() throws Exception {
        mvc.perform(get("/api/focos").header("Authorization", bearer("CIUDADANO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void operadorListaYObtieneFocoConCabeceraXInstance() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        mvc.perform(get("/api/focos").header("Authorization", bearer("OPERADOR")))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Instance"))
                .andExpect(jsonPath("$[0].id").value(f.getId()));
        mvc.perform(get("/api/focos/" + f.getId()).header("Authorization", bearer("BRIGADISTA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("POSIBLE"))
                .andExpect(jsonPath("$.reporteId").value(f.getReporteId()));
        mvc.perform(get("/api/focos/999999").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void healthEsPublico() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    // ---------- confirmar / descartar

    @Test
    void confirmarLlamaAReportesYGuarda() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        String auth = bearer("OPERADOR");
        mvc.perform(put("/api/focos/" + f.getId() + "/confirmar").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVO"));
        verify(reportes).cambiarEstado(f.getReporteId(), "CONFIRMADO", auth);
        assertThat(focos.findById(f.getId()).orElseThrow().getEstado()).isEqualTo(EstadoFoco.ACTIVO);
    }

    @Test
    void confirmarFocoYaActivoDevuelve409SinLlamarARemoto() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        mvc.perform(put("/api/focos/" + f.getId() + "/confirmar").header("Authorization", bearer("OPERADOR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"));
        verify(reportes, never()).cambiarEstado(any(), any(), any());
    }

    @Test
    void descartarGuardaMotivo() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        mvc.perform(put("/api/focos/" + f.getId() + "/descartar").header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"FALSA_ALARMA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("DESCARTADO"))
                .andExpect(jsonPath("$.motivoDescarte").value("FALSA_ALARMA"));
        verify(reportes).cambiarEstado(eq(f.getReporteId()), eq("DESCARTADO"), any());
    }

    @Test
    void descartarSinMotivoDevuelve400() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        mvc.perform(put("/api/focos/" + f.getId() + "/descartar").header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void descartarFocoActivoDevuelve409() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        mvc.perform(put("/api/focos/" + f.getId() + "/descartar").header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"DUPLICADO\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void ciudadanoNoPuedeConfirmar() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        mvc.perform(put("/api/focos/" + f.getId() + "/confirmar").header("Authorization", bearer("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void reportesCaidoDevuelve503YNoCambiaElFoco() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        doThrow(ApiException.noDisponible("ms-reportes no disponible"))
                .when(reportes).cambiarEstado(any(), any(), any());
        mvc.perform(put("/api/focos/" + f.getId() + "/confirmar").header("Authorization", bearer("OPERADOR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.error").value("Service Unavailable"));
        assertThat(focos.findById(f.getId()).orElseThrow().getEstado()).isEqualTo(EstadoFoco.POSIBLE);
    }

    // ---------- asignaciones

    private String asignar(Foco f, long brigadaId, int estadoEsperado) throws Exception {
        return mvc.perform(post("/api/focos/" + f.getId() + "/asignaciones")
                        .header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"brigadaId\":" + brigadaId + "}"))
                .andExpect(status().is(estadoEsperado))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void asignarCreaAsignacionEIncrementaVersionDelFoco() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        Long versionAntes = focos.findById(f.getId()).orElseThrow().getVersion();
        brigada(5, true);
        mvc.perform(post("/api/focos/" + f.getId() + "/asignaciones").header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"brigadaId\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.brigadaId").value(5))
                .andExpect(jsonPath("$.termino").doesNotExist());
        assertThat(focos.findById(f.getId()).orElseThrow().getVersion()).isGreaterThan(versionAntes);
        assertThat(asignaciones.existsByBrigadaIdAndTerminoIsNull(5L)).isTrue();
    }

    @Test
    void brigadaOcupadaDevuelve409() throws Exception {
        Foco a = foco(EstadoFoco.ACTIVO);
        Foco b = foco(EstadoFoco.ACTIVO);
        brigada(5, true);
        asignar(a, 5, 201);
        asignar(b, 5, 409);
        assertThat(asignaciones.count()).isEqualTo(1);
    }

    @Test
    void brigadaInactivaDevuelve409() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        brigada(6, false);
        asignar(f, 6, 409);
        assertThat(asignaciones.count()).isZero();
    }

    @Test
    void asignarAFocoNoActivoDevuelve409() throws Exception {
        Foco f = foco(EstadoFoco.POSIBLE);
        brigada(5, true);
        asignar(f, 5, 409);
    }

    @Test
    void asignarConBrigadaInexistenteDevuelve404() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        when(usuarios.obtenerBrigada(eq(77L), any())).thenThrow(ApiException.noEncontrado("no existe"));
        asignar(f, 77, 404);
    }

    @Test
    void usuariosCaidoAlAsignarDevuelve503() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        when(usuarios.obtenerBrigada(any(), any())).thenThrow(ApiException.noDisponible("ms-usuarios no disponible"));
        asignar(f, 5, 503);
        assertThat(asignaciones.count()).isZero();
    }

    @Test
    void asignarSinBrigadaIdDevuelve400() throws Exception {
        Foco f = foco(EstadoFoco.ACTIVO);
        mvc.perform(post("/api/focos/" + f.getId() + "/asignaciones").header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- avance

    private Foco focoConBrigada(long brigadaId) {
        Foco f = foco(EstadoFoco.ACTIVO);
        asignaciones.save(new Asignacion(brigadaId, f));
        return f;
    }

    private org.springframework.test.web.servlet.ResultActions avance(Foco f, String estado) throws Exception {
        return mvc.perform(put("/api/focos/" + f.getId() + "/avance").header("Authorization", bearer("BRIGADISTA"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"" + estado + "\"}"));
    }

    private void brigadistaDe(Long brigadaId) {
        when(usuarios.obtenerMe(any())).thenReturn(new UsuarioMeResponse(7L, "Bri", "b@incendios.cl", "BRIGADISTA", brigadaId));
    }

    @Test
    void brigadistaAvanzaYAlExtinguirCierraAsignaciones() throws Exception {
        Foco f = focoConBrigada(5);
        brigadistaDe(5L);
        avance(f, "CONTROLADO").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CONTROLADO"));
        assertThat(asignaciones.existsByBrigadaIdAndTerminoIsNull(5L)).isTrue();
        avance(f, "EXTINGUIDO").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("EXTINGUIDO"))
                .andExpect(jsonPath("$.asignaciones[0].termino").exists());
        assertThat(asignaciones.existsByBrigadaIdAndTerminoIsNull(5L)).isFalse();
    }

    @Test
    void avanceSaltandoEstadosDevuelve409() throws Exception {
        Foco f = focoConBrigada(5);
        brigadistaDe(5L);
        avance(f, "EXTINGUIDO").andExpect(status().isConflict());
    }

    @Test
    void avanceConEstadoNoPermitidoDevuelve400() throws Exception {
        Foco f = focoConBrigada(5);
        brigadistaDe(5L);
        avance(f, "ACTIVO").andExpect(status().isBadRequest());
    }

    @Test
    void brigadistaDeOtraBrigadaOSinBrigadaRecibe403() throws Exception {
        Foco f = focoConBrigada(5);
        brigadistaDe(9L);
        avance(f, "CONTROLADO").andExpect(status().isForbidden());
        brigadistaDe(null);
        avance(f, "CONTROLADO").andExpect(status().isForbidden());
        assertThat(focos.findById(f.getId()).orElseThrow().getEstado()).isEqualTo(EstadoFoco.ACTIVO);
    }

    @Test
    void operadorNoPuedeAvanzar() throws Exception {
        Foco f = focoConBrigada(5);
        mvc.perform(put("/api/focos/" + f.getId() + "/avance").header("Authorization", bearer("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"CONTROLADO\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void usuariosCaidoAlAvanzarDevuelve503() throws Exception {
        Foco f = focoConBrigada(5);
        when(usuarios.obtenerMe(any())).thenThrow(ApiException.noDisponible("ms-usuarios no disponible"));
        avance(f, "CONTROLADO").andExpect(status().isServiceUnavailable());
    }
}
