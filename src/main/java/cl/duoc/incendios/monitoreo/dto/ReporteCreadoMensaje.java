package cl.duoc.incendios.monitoreo.dto;

/** Contenido util del mensaje SQS {"tipo":"ReporteCreado",...}. */
public record ReporteCreadoMensaje(Long reporteId, Double latitud, Double longitud, String descripcion) {
}
