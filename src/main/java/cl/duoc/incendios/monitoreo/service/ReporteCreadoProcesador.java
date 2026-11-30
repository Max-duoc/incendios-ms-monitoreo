package cl.duoc.incendios.monitoreo.service;

import cl.duoc.incendios.monitoreo.dto.ReporteCreadoMensaje;
import cl.duoc.incendios.monitoreo.exception.MensajeInvalidoException;
import cl.duoc.incendios.monitoreo.model.Foco;
import cl.duoc.incendios.monitoreo.repository.FocoRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Procesa UN mensaje dentro de su propia transaccion. Es un bean aparte del consumidor que sondea y borra:
 * el commit ocurre al salir de {@link #registrar}, y solo entonces el consumidor borra el mensaje.
 */
@Service
public class ReporteCreadoProcesador {

    private static final Logger log = LoggerFactory.getLogger(ReporteCreadoProcesador.class);
    private static final String TIPO = "ReporteCreado";

    private final FocoRepository focoRepository;
    private final ObjectMapper mapper;

    public ReporteCreadoProcesador(FocoRepository focoRepository, ObjectMapper mapper) {
        this.focoRepository = focoRepository;
        this.mapper = mapper;
    }

    /** Valida el cuerpo; lanza {@link MensajeInvalidoException} si falta algo. Sin acceso a BD. */
    public ReporteCreadoMensaje parsear(String cuerpo) {
        JsonNode raiz;
        try {
            raiz = mapper.readTree(cuerpo);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new MensajeInvalidoException("Cuerpo no es JSON valido", e);
        }
        if (raiz == null || !raiz.isObject()) {
            throw new MensajeInvalidoException("Cuerpo no es un objeto JSON");
        }
        if (!raiz.path("tipo").isTextual() || !TIPO.equals(raiz.get("tipo").asText())) {
            throw new MensajeInvalidoException("Falta tipo=" + TIPO);
        }
        if (!raiz.path("reporteId").isIntegralNumber()) {
            throw new MensajeInvalidoException("Falta reporteId numerico");
        }
        if (!raiz.path("latitud").isNumber() || !raiz.path("longitud").isNumber()) {
            throw new MensajeInvalidoException("Faltan latitud y longitud numericas");
        }
        String descripcion = raiz.path("descripcion").isTextual() ? raiz.get("descripcion").asText() : null;
        return new ReporteCreadoMensaje(raiz.get("reporteId").asLong(), raiz.get("latitud").asDouble(),
                raiz.get("longitud").asDouble(), descripcion);
    }

    public boolean existe(Long reporteId) {
        return focoRepository.existsByReporteId(reporteId);
    }

    /**
     * Crea el foco POSIBLE (o lo da por procesado si el reporte ya existe) y devuelve su id.
     * Una insercion concurrente del mismo reporte lanza DataIntegrityViolationException (se hizo rollback).
     */
    @Transactional
    public Long registrar(ReporteCreadoMensaje msg, String messageId) {
        return focoRepository.findByReporteId(msg.reporteId())
                .map(existente -> {
                    log.info("Mensaje duplicado, reporteId={} ya tiene focoId={} messageId={}",
                            msg.reporteId(), existente.getId(), messageId);
                    return existente.getId();
                })
                .orElseGet(() -> {
                    Foco foco = focoRepository.saveAndFlush(
                            new Foco(msg.reporteId(), msg.latitud(), msg.longitud(), msg.descripcion()));
                    log.info("Foco creado reporteId={} focoId={} messageId={}",
                            msg.reporteId(), foco.getId(), messageId);
                    return foco.getId();
                });
    }
}
