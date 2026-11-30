package cl.duoc.incendios.monitoreo.service;

import cl.duoc.incendios.monitoreo.dto.ReporteCreadoMensaje;
import cl.duoc.incendios.monitoreo.exception.MensajeInvalidoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

/**
 * Sondea SQS (long polling) y borra cada mensaje SOLO despues de que {@link ReporteCreadoProcesador} confirmo
 * su transaccion. Esta clase NO es transaccional. Lo invalido o fallido no se borra: SQS lo reentrega y,
 * tras 3 intentos, lo manda a la DLQ.
 */
@Component
@ConditionalOnProperty(name = "sqs.enabled", havingValue = "true", matchIfMissing = true)
public class ReporteCreadoConsumidor {

    private static final Logger log = LoggerFactory.getLogger(ReporteCreadoConsumidor.class);

    private final SqsClient sqs;
    private final ReporteCreadoProcesador procesador;
    private final String queueUrl;

    public ReporteCreadoConsumidor(SqsClient sqs, ReporteCreadoProcesador procesador,
                                   @Value("${sqs.queue-url:}") String queueUrl) {
        if (queueUrl == null || queueUrl.isBlank()) {
            throw new IllegalStateException("SQS_QUEUE_URL es obligatoria cuando SQS_ENABLED=true");
        }
        this.sqs = sqs;
        this.procesador = procesador;
        this.queueUrl = queueUrl;
    }

    @Scheduled(fixedDelayString = "${sqs.poll-delay-ms:1000}")
    public void sondear() {
        try {
            procesarLote();
        } catch (RuntimeException e) {
            log.error("Fallo al sondear SQS: {}", e.toString());
        }
    }

    public void procesarLote() {
        ReceiveMessageResponse respuesta = sqs.receiveMessage(ReceiveMessageRequest.builder()
                .queueUrl(queueUrl)
                .maxNumberOfMessages(10)
                .waitTimeSeconds(10)
                .build());
        for (Message mensaje : respuesta.messages()) {
            procesarMensaje(mensaje);
        }
    }

    private void procesarMensaje(Message mensaje) {
        String messageId = mensaje.messageId();
        try {
            ReporteCreadoMensaje datos = procesador.parsear(mensaje.body());
            try {
                procesador.registrar(datos, messageId); // la transaccion ya hizo commit al volver
            } catch (DataIntegrityViolationException e) {
                // otra replica inserto el mismo reporte a la vez: ya esta procesado
                if (!procesador.existe(datos.reporteId())) {
                    throw e;
                }
                log.info("Insercion concurrente reporteId={} messageId={}: ya procesado", datos.reporteId(), messageId);
            }
            sqs.deleteMessage(DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(mensaje.receiptHandle())
                    .build());
        } catch (MensajeInvalidoException e) {
            log.warn("Mensaje invalido messageId={} (no se borra, ira a la DLQ): {}", messageId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Error procesando messageId={} (no se borra): {}", messageId, e.toString());
        }
    }
}
