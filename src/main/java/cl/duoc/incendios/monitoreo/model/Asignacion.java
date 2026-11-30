package cl.duoc.incendios.monitoreo.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "asignacion")
public class Asignacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "brigada_id", nullable = false)
    private Long brigadaId;

    @Column(nullable = false)
    private Instant inicio;

    @Column
    private Instant termino;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "foco_id", nullable = false)
    private Foco foco;

    protected Asignacion() {
    }

    public Asignacion(Long brigadaId, Foco foco) {
        this.brigadaId = brigadaId;
        this.foco = foco;
        this.inicio = Instant.now();
    }

    public Long getId() { return id; }
    public Long getBrigadaId() { return brigadaId; }
    public Instant getInicio() { return inicio; }
    public Instant getTermino() { return termino; }
    public void setTermino(Instant termino) { this.termino = termino; }
    public Foco getFoco() { return foco; }
}
