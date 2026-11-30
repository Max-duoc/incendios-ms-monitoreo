package cl.duoc.incendios.monitoreo.dto;

import cl.duoc.incendios.monitoreo.model.EstadoFoco;
import jakarta.validation.constraints.NotNull;

/** Solo se admite CONTROLADO o EXTINGUIDO (se valida en el servicio). */
public record AvanceRequest(@NotNull EstadoFoco estado) {
}
