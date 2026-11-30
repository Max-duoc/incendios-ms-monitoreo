package cl.duoc.incendios.monitoreo.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "foco")
public class Foco {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reporte_id", nullable = false, unique = true)
    private Long reporteId;

    @Column(nullable = false)
    private Double latitud;

    @Column(nullable = false)
    private Double longitud;

    @Column(length = 2000)
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoFoco estado;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_descarte", length = 20)
    private MotivoDescarte motivoDescarte;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Version
    private Long version;

    @OneToMany(mappedBy = "foco", cascade = CascadeType.ALL)
    @OrderBy("id ASC")
    private List<Asignacion> asignaciones = new ArrayList<>();

    protected Foco() {
    }

    public Foco(Long reporteId, Double latitud, Double longitud, String descripcion) {
        this.reporteId = reporteId;
        this.latitud = latitud;
        this.longitud = longitud;
        this.descripcion = descripcion;
        this.estado = EstadoFoco.POSIBLE;
        this.creadoEn = Instant.now();
    }

    public Long getId() { return id; }
    public Long getReporteId() { return reporteId; }
    public Double getLatitud() { return latitud; }
    public Double getLongitud() { return longitud; }
    public String getDescripcion() { return descripcion; }
    public EstadoFoco getEstado() { return estado; }
    public void setEstado(EstadoFoco estado) { this.estado = estado; }
    public MotivoDescarte getMotivoDescarte() { return motivoDescarte; }
    public void setMotivoDescarte(MotivoDescarte motivoDescarte) { this.motivoDescarte = motivoDescarte; }
    public Instant getCreadoEn() { return creadoEn; }
    public Long getVersion() { return version; }
    public List<Asignacion> getAsignaciones() { return asignaciones; }
}
