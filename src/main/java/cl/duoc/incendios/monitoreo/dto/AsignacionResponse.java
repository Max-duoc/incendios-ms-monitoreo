package cl.duoc.incendios.monitoreo.dto;

import cl.duoc.incendios.monitoreo.model.Asignacion;
import java.time.Instant;

public record AsignacionResponse(Long id, Long brigadaId, Instant inicio, Instant termino) {

    public static AsignacionResponse from(Asignacion a) {
        return new AsignacionResponse(a.getId(), a.getBrigadaId(), a.getInicio(), a.getTermino());
    }
}
