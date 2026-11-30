package cl.duoc.incendios.monitoreo.repository;

import cl.duoc.incendios.monitoreo.model.Foco;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FocoRepository extends JpaRepository<Foco, Long> {

    boolean existsByReporteId(Long reporteId);

    Optional<Foco> findByReporteId(Long reporteId);

    @Query("select distinct f from Foco f left join fetch f.asignaciones order by f.id")
    List<Foco> listarConAsignaciones();

    /** Carga el foco forzando el incremento de su version al confirmar la transaccion. */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select f from Foco f where f.id = :id")
    Optional<Foco> buscarParaAsignar(@Param("id") Long id);
}
