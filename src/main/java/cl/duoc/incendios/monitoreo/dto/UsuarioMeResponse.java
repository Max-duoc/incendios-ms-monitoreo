package cl.duoc.incendios.monitoreo.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Respuesta de ms-usuarios GET /api/usuarios/me. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UsuarioMeResponse(Long id, String nombre, String email, String rol, Long brigadaId) {
}
