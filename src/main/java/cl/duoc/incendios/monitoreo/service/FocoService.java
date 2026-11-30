package cl.duoc.incendios.monitoreo.service;

import cl.duoc.incendios.monitoreo.dto.AsignacionResponse;
import cl.duoc.incendios.monitoreo.dto.BrigadaResponse;
import cl.duoc.incendios.monitoreo.dto.FocoResponse;
import cl.duoc.incendios.monitoreo.dto.UsuarioMeResponse;
import cl.duoc.incendios.monitoreo.exception.ApiException;
import cl.duoc.incendios.monitoreo.model.Asignacion;
import cl.duoc.incendios.monitoreo.model.EstadoFoco;
import cl.duoc.incendios.monitoreo.model.Foco;
import cl.duoc.incendios.monitoreo.model.MotivoDescarte;
import cl.duoc.incendios.monitoreo.repository.AsignacionRepository;
import cl.duoc.incendios.monitoreo.repository.FocoRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Las llamadas HTTP a otros servicios se hacen FUERA de la transaccion de BD; cada escritura corre en su propio
 * TransactionTemplate (sin autoinvocacion de metodos @Transactional).
 */
@Service
public class FocoService {

    private final FocoRepository focoRepository;
    private final AsignacionRepository asignacionRepository;
    private final ReportesClient reportesClient;
    private final UsuariosClient usuariosClient;
    private final TransactionTemplate tx;

    public FocoService(FocoRepository focoRepository, AsignacionRepository asignacionRepository,
                       ReportesClient reportesClient, UsuariosClient usuariosClient,
                       PlatformTransactionManager transactionManager) {
        this.focoRepository = focoRepository;
        this.asignacionRepository = asignacionRepository;
        this.reportesClient = reportesClient;
        this.usuariosClient = usuariosClient;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public List<FocoResponse> listar() {
        return focoRepository.listarConAsignaciones().stream().map(FocoResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public FocoResponse obtener(Long id) {
        return FocoResponse.from(buscar(id));
    }

    public FocoResponse confirmar(Long id, String authorization) {
        Foco previo = buscar(id);
        validarTransicion(previo, EstadoFoco.ACTIVO);
        reportesClient.cambiarEstado(previo.getReporteId(), "CONFIRMADO", authorization);
        return tx.execute(status -> {
            Foco foco = buscar(id);
            validarTransicion(foco, EstadoFoco.ACTIVO);
            foco.setEstado(EstadoFoco.ACTIVO);
            return FocoResponse.from(focoRepository.save(foco));
        });
    }

    public FocoResponse descartar(Long id, MotivoDescarte motivo, String authorization) {
        Foco previo = buscar(id);
        validarTransicion(previo, EstadoFoco.DESCARTADO);
        reportesClient.cambiarEstado(previo.getReporteId(), "DESCARTADO", authorization);
        return tx.execute(status -> {
            Foco foco = buscar(id);
            validarTransicion(foco, EstadoFoco.DESCARTADO);
            foco.setEstado(EstadoFoco.DESCARTADO);
            foco.setMotivoDescarte(motivo);
            return FocoResponse.from(focoRepository.save(foco));
        });
    }

    public AsignacionResponse asignar(Long id, Long brigadaId, String authorization) {
        exigirActivo(buscar(id));
        BrigadaResponse brigada = usuariosClient.obtenerBrigada(brigadaId, authorization);
        if (brigada == null || !Boolean.TRUE.equals(brigada.activa())) {
            throw ApiException.conflicto("La brigada " + brigadaId + " no esta activa");
        }
        try {
            return tx.execute(status -> {
                // fuerza el incremento de version del foco: serializa asignaciones concurrentes
                Foco foco = focoRepository.buscarParaAsignar(id)
                        .orElseThrow(() -> ApiException.noEncontrado("Foco " + id + " no existe"));
                exigirActivo(foco);
                if (asignacionRepository.existsByBrigadaIdAndTerminoIsNull(brigadaId)) {
                    throw brigadaOcupada(brigadaId);
                }
                return AsignacionResponse.from(asignacionRepository.saveAndFlush(new Asignacion(brigadaId, foco)));
            });
        } catch (DataIntegrityViolationException e) {
            // indice unico parcial uq_brigada_ocupada (carrera entre dos asignaciones)
            throw brigadaOcupada(brigadaId);
        }
    }

    public FocoResponse avanzar(Long id, EstadoFoco destino, String authorization) {
        if (destino != EstadoFoco.CONTROLADO && destino != EstadoFoco.EXTINGUIDO) {
            throw ApiException.solicitudInvalida("El estado debe ser CONTROLADO o EXTINGUIDO");
        }
        buscar(id);
        UsuarioMeResponse me = usuariosClient.obtenerMe(authorization);
        if (me == null || me.brigadaId() == null) {
            throw ApiException.prohibido("El usuario no pertenece a una brigada");
        }
        Long brigadaId = me.brigadaId();
        return tx.execute(status -> {
            Foco foco = buscar(id);
            if (!asignacionRepository.existsByFocoIdAndBrigadaIdAndTerminoIsNull(id, brigadaId)) {
                throw ApiException.prohibido("Su brigada no tiene una asignacion abierta en este foco");
            }
            validarTransicion(foco, destino);
            foco.setEstado(destino);
            if (destino == EstadoFoco.EXTINGUIDO) {
                Instant ahora = Instant.now();
                asignacionRepository.findByFocoIdAndTerminoIsNull(id).forEach(a -> a.setTermino(ahora));
            }
            return FocoResponse.from(focoRepository.save(foco));
        });
    }

    private Foco buscar(Long id) {
        return focoRepository.findById(id)
                .orElseThrow(() -> ApiException.noEncontrado("Foco " + id + " no existe"));
    }

    private static void validarTransicion(Foco foco, EstadoFoco destino) {
        if (!foco.getEstado().puedePasarA(destino)) {
            throw ApiException.conflicto("Transicion invalida: " + foco.getEstado() + " -> " + destino);
        }
    }

    private static void exigirActivo(Foco foco) {
        if (foco.getEstado() != EstadoFoco.ACTIVO) {
            throw ApiException.conflicto("El foco debe estar ACTIVO para asignar brigadas (estado "
                    + foco.getEstado() + ")");
        }
    }

    private static ApiException brigadaOcupada(Long brigadaId) {
        return ApiException.conflicto("La brigada " + brigadaId + " ya tiene una asignacion abierta");
    }
}
