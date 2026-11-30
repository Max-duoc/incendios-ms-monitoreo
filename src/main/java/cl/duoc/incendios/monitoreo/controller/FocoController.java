package cl.duoc.incendios.monitoreo.controller;

import cl.duoc.incendios.monitoreo.dto.AsignacionResponse;
import cl.duoc.incendios.monitoreo.dto.AsignarRequest;
import cl.duoc.incendios.monitoreo.dto.AvanceRequest;
import cl.duoc.incendios.monitoreo.dto.DescartarRequest;
import cl.duoc.incendios.monitoreo.dto.FocoResponse;
import cl.duoc.incendios.monitoreo.service.FocoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/focos")
public class FocoController {

    private final FocoService service;

    public FocoController(FocoService service) {
        this.service = service;
    }

    @GetMapping
    public List<FocoResponse> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    public FocoResponse obtener(@PathVariable Long id) {
        return service.obtener(id);
    }

    @PutMapping("/{id}/confirmar")
    public FocoResponse confirmar(@PathVariable Long id,
                                  @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return service.confirmar(id, authorization);
    }

    @PutMapping("/{id}/descartar")
    public FocoResponse descartar(@PathVariable Long id, @Valid @RequestBody DescartarRequest request,
                                  @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return service.descartar(id, request.motivo(), authorization);
    }

    @PostMapping("/{id}/asignaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public AsignacionResponse asignar(@PathVariable Long id, @Valid @RequestBody AsignarRequest request,
                                      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return service.asignar(id, request.brigadaId(), authorization);
    }

    @PutMapping("/{id}/avance")
    public FocoResponse avanzar(@PathVariable Long id, @Valid @RequestBody AvanceRequest request,
                                @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return service.avanzar(id, request.estado(), authorization);
    }
}
