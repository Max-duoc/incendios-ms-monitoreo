package cl.duoc.incendios.monitoreo.service;

import cl.duoc.incendios.monitoreo.exception.ApiException;
import java.util.function.Supplier;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Traduce los errores de servicios remotos al contrato (404, 409, 403, 503). */
final class RemotoSupport {

    private RemotoSupport() {
    }

    static <T> T ejecutar(String servicio, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (RestClientResponseException e) {
            int codigo = e.getStatusCode().value();
            switch (codigo) {
                case 404:
                    throw ApiException.noEncontrado("Recurso no encontrado en " + servicio);
                case 409:
                    throw ApiException.conflicto("Conflicto reportado por " + servicio);
                case 401:
                case 403:
                    throw ApiException.prohibido(servicio + " rechazo la solicitud por permisos");
                default:
                    throw ApiException.noDisponible(servicio + " no disponible (HTTP " + codigo + ")");
            }
        } catch (RestClientException e) {
            throw ApiException.noDisponible(servicio + " no disponible");
        }
    }
}
