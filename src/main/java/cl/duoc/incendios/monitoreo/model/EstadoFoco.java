package cl.duoc.incendios.monitoreo.model;

/** POSIBLE -> ACTIVO -> CONTROLADO -> EXTINGUIDO; POSIBLE -> DESCARTADO. */
public enum EstadoFoco {
    POSIBLE, ACTIVO, CONTROLADO, EXTINGUIDO, DESCARTADO;

    public boolean puedePasarA(EstadoFoco destino) {
        return switch (this) {
            case POSIBLE -> destino == ACTIVO || destino == DESCARTADO;
            case ACTIVO -> destino == CONTROLADO;
            case CONTROLADO -> destino == EXTINGUIDO;
            case EXTINGUIDO, DESCARTADO -> false;
        };
    }
}
