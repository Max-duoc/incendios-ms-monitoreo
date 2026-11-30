package cl.duoc.incendios.monitoreo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AsignarRequest(@NotNull @Positive Long brigadaId) {
}
