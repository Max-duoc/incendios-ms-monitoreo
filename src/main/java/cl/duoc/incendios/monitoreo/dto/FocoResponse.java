package cl.duoc.incendios.monitoreo.dto;

import cl.duoc.incendios.monitoreo.model.EstadoFoco;
import cl.duoc.incendios.monitoreo.model.Foco;
import cl.duoc.incendios.monitoreo.model.MotivoDescarte;
import java.time.Instant;
import java.util.List;

public record FocoResponse(Long id, Long reporteId, Double latitud, Double longitud, String descripcion,
                           EstadoFoco estado, MotivoDescarte motivoDescarte, Instant creadoEn,
                           List<AsignacionResponse> asignaciones) {

    /** Debe llamarse dentro de una transaccion (lee las asignaciones perezosas). */
    public static FocoResponse from(Foco f) {
        return new FocoResponse(f.getId(), f.getReporteId(), f.getLatitud(), f.getLongitud(), f.getDescripcion(),
                f.getEstado(), f.getMotivoDescarte(), f.getCreadoEn(),
                f.getAsignaciones().stream().map(AsignacionResponse::from).toList());
    }
}
