package cl.duoc.incendios.monitoreo.exception;

/** Mensaje SQS mal formado o incompleto: no se borra de la cola. */
public class MensajeInvalidoException extends RuntimeException {

    public MensajeInvalidoException(String mensaje) {
        super(mensaje);
    }

    public MensajeInvalidoException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
