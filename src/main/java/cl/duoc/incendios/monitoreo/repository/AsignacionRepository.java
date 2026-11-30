package cl.duoc.incendios.monitoreo.repository;

import cl.duoc.incendios.monitoreo.model.Asignacion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AsignacionRepository extends JpaRepository<Asignacion, Long> {

    boolean existsByBrigadaIdAndTerminoIsNull(Long brigadaId);

    boolean existsByFocoIdAndBrigadaIdAndTerminoIsNull(Long focoId, Long brigadaId);

    List<Asignacion> findByFocoIdAndTerminoIsNull(Long focoId);
}
