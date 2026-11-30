package cl.duoc.incendios.monitoreo.config;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Crea (idempotente) el indice unico parcial que impide dos asignaciones abiertas para la misma brigada.
 * Solo aplica en PostgreSQL.
 */
@Component
public class IndiceBrigadaOcupada implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IndiceBrigadaOcupada.class);
    static final String SQL = "CREATE UNIQUE INDEX IF NOT EXISTS uq_brigada_ocupada "
            + "ON asignacion (brigada_id) WHERE termino IS NULL";

    private final DataSource dataSource;

    public IndiceBrigadaOcupada(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String producto;
        try (var conexion = dataSource.getConnection()) {
            producto = conexion.getMetaData().getDatabaseProductName();
        }
        if (producto == null || !producto.toLowerCase().contains("postgresql")) {
            log.info("Base {} no es PostgreSQL: no se crea el indice uq_brigada_ocupada", producto);
            return;
        }
        try {
            new JdbcTemplate(dataSource).execute(SQL);
            log.info("Indice uq_brigada_ocupada verificado");
        } catch (RuntimeException e) {
            // varias replicas pueden crearlo a la vez; la otra gana la carrera
            log.warn("No se pudo crear uq_brigada_ocupada (puede existir ya): {}", e.getMessage());
        }
    }
}
