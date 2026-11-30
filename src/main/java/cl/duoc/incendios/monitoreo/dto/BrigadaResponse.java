package cl.duoc.incendios.monitoreo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Respuesta de ms-usuarios GET /api/brigadas/{id}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BrigadaResponse(Long id, String nombre, String zona, Boolean activa) {
}
