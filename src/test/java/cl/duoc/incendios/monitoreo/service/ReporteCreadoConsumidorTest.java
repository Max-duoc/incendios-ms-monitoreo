package cl.duoc.incendios.monitoreo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.duoc.incendios.monitoreo.dto.ReporteCreadoMensaje;
import cl.duoc.incendios.monitoreo.repository.AsignacionRepository;
import cl.duoc.incendios.monitoreo.repository.FocoRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

@SpringBootTest
@ActiveProfiles("test")
class ReporteCreadoConsumidorTest {

    private static final String COLA = "http://localhost:9324/000000000000/reportes";

    @Autowired ReporteCreadoProcesador procesador;
    @Autowired FocoRepository focos;
    @Autowired AsignacionRepository asignaciones;

    SqsClient sqs;
    ReporteCreadoConsumidor consumidor;

    @BeforeEach
    void preparar() {
        asignaciones.deleteAll();
        focos.deleteAll();
        sqs = mock(SqsClient.class);
        consumidor = new ReporteCreadoConsumidor(sqs, procesador, COLA);
    }

    private static String json(long reporteId) {
        return "{\"tipo\":\"ReporteCreado\",\"reporteId\":" + reporteId + ",\"usuarioId\":2,"
                + "\"descripcion\":\"humo\",\"latitud\":-33.4,\"longitud\":-70.6,\"creadoEn\":\"2026-11-30T22:00:00Z\"}";
    }

    private void recibe(Message... mensajes) {
        when(sqs.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(mensajes).build());
    }

    private static Message msg(String id, String cuerpo) {
        return Message.builder().messageId(id).receiptHandle("rh-" + id).body(cuerpo).build();
    }

    @Test
    void creaFocoPosibleYBorraElMensajeSoloDespuesDelCommit() {
        List<Boolean> focoVisibleAlBorrar = new ArrayList<>();
        when(sqs.deleteMessage(any(DeleteMessageRequest.class))).thenAnswer(inv -> {
            // otra conexion/transaccion ya ve el foco: el commit ocurrio antes del borrado
            focoVisibleAlBorrar.add(focos.existsByReporteId(10L));
            return null;
        });
        recibe(msg("m1", json(10)));

        consumidor.procesarLote();

        ArgumentCaptor<ReceiveMessageRequest> recibido = ArgumentCaptor.forClass(ReceiveMessageRequest.class);
        verify(sqs).receiveMessage(recibido.capture());
        assertThat(recibido.getValue().waitTimeSeconds()).isEqualTo(10);
        assertThat(recibido.getValue().maxNumberOfMessages()).isEqualTo(10);
        assertThat(focoVisibleAlBorrar).containsExactly(true);
        var foco = focos.findByReporteId(10L).orElseThrow();
        assertThat(foco.getEstado().name()).isEqualTo("POSIBLE");
        assertThat(foco.getDescripcion()).isEqualTo("humo");
        ArgumentCaptor<DeleteMessageRequest> borrado = ArgumentCaptor.forClass(DeleteMessageRequest.class);
        verify(sqs).deleteMessage(borrado.capture());
        assertThat(borrado.getValue().receiptHandle()).isEqualTo("rh-m1");
        assertThat(borrado.getValue().queueUrl()).isEqualTo(COLA);
    }

    @Test
    void mensajeDuplicadoEsIdempotenteYSeBorra() {
        recibe(msg("m1", json(20)), msg("m2", json(20)));

        consumidor.procesarLote();
        consumidor.procesarLote();

        assertThat(focos.count()).isEqualTo(1);
        verify(sqs, times(4)).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void mensajesInvalidosNoSeBorranNiCreanFoco() {
        recibe(
                msg("a", "esto no es json"),
                msg("b", "{\"tipo\":\"ReporteCreado\",\"reporteId\":1,\"longitud\":-70.6}"),
                msg("c", "{\"reporteId\":1,\"latitud\":-33.4,\"longitud\":-70.6}"),
                msg("d", "{\"tipo\":\"Otro\",\"reporteId\":1,\"latitud\":-33.4,\"longitud\":-70.6}"),
                msg("e", "{\"tipo\":\"ReporteCreado\",\"latitud\":-33.4,\"longitud\":-70.6}"),
                msg("f", "[1,2]"));

        consumidor.procesarLote();

        assertThat(focos.count()).isZero();
        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void mensajeInvalidoNoImpideProcesarElSiguiente() {
        recibe(msg("a", "basura"), msg("b", json(30)));

        consumidor.procesarLote();

        assertThat(focos.existsByReporteId(30L)).isTrue();
        ArgumentCaptor<DeleteMessageRequest> borrado = ArgumentCaptor.forClass(DeleteMessageRequest.class);
        verify(sqs, times(1)).deleteMessage(borrado.capture());
        assertThat(borrado.getValue().receiptHandle()).isEqualTo("rh-b");
    }

    @Test
    void falloDeBaseDeDatosNoBorraElMensaje() {
        ReporteCreadoProcesador falla = mock(ReporteCreadoProcesador.class);
        when(falla.parsear(any())).thenReturn(new ReporteCreadoMensaje(40L, -33.4, -70.6, "x"));
        when(falla.registrar(any(), any())).thenThrow(new IllegalStateException("BD caida"));
        recibe(msg("m", json(40)));

        new ReporteCreadoConsumidor(sqs, falla, COLA).procesarLote();

        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void insercionConcurrenteDelMismoReporteSeDaPorProcesada() {
        ReporteCreadoProcesador concurrente = mock(ReporteCreadoProcesador.class);
        when(concurrente.parsear(any())).thenReturn(new ReporteCreadoMensaje(50L, -33.4, -70.6, "x"));
        when(concurrente.registrar(any(), any())).thenThrow(new DataIntegrityViolationException("uk reporte_id"));
        when(concurrente.existe(50L)).thenReturn(true);
        recibe(msg("m", json(50)));

        new ReporteCreadoConsumidor(sqs, concurrente, COLA).procesarLote();

        verify(sqs, times(1)).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void violacionDeIntegridadSinFocoExistenteNoBorra() {
        ReporteCreadoProcesador raro = mock(ReporteCreadoProcesador.class);
        when(raro.parsear(any())).thenReturn(new ReporteCreadoMensaje(60L, -33.4, -70.6, "x"));
        when(raro.registrar(any(), any())).thenThrow(new DataIntegrityViolationException("otra restriccion"));
        when(raro.existe(60L)).thenReturn(false);
        recibe(msg("m", json(60)));

        new ReporteCreadoConsumidor(sqs, raro, COLA).procesarLote();

        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void sondearNoLanzaSiSqsFalla() {
        when(sqs.receiveMessage(any(ReceiveMessageRequest.class))).thenThrow(new IllegalStateException("sin red"));
        consumidor.sondear();
        verify(sqs, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void colaVaciaEsObligatoriaSiSqsHabilitado() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> new ReporteCreadoConsumidor(sqs, procesador, " "));
    }
}
