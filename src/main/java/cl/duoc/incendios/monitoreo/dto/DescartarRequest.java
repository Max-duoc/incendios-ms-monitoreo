package cl.duoc.incendios.monitoreo.dto;

import cl.duoc.incendios.monitoreo.model.MotivoDescarte;
import jakarta.validation.constraints.NotNull;

public record DescartarRequest(@NotNull MotivoDescarte motivo) {
}
