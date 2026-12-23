package com.qt.domain.comprobante;

import java.util.List;

/** Lo que SUNAT respondió sobre un comprobante. {@code constancia} es el ZIP de la CDR, si hubo. */
public record RespuestaSunat(String codigo, String descripcion, List<String> observaciones, byte[] constancia) {

    private static final int RECHAZO_DESDE = 2000;
    private static final int RECHAZO_HASTA = 3999;

    public RespuestaSunat {
        observaciones = List.copyOf(observaciones);
    }

    public static RespuestaSunat sinConstancia(String codigo, String descripcion) {
        return new RespuestaSunat(codigo, descripcion, List.of(), null);
    }

    /**
     * Rangos de SUNAT: 0 es aceptado; de 2000 a 3999, rechazado; desde 4000, aceptado con
     * observaciones; lo demás significa que el envío no se procesó.
     */
    public EstadoComprobante estado() {
        if (!codigo.matches("\\d{1,4}")) {
            return EstadoComprobante.ERROR_ENVIO;
        }
        int valor = Integer.parseInt(codigo);
        if (valor == 0) {
            return observaciones.isEmpty() ? EstadoComprobante.ACEPTADO : EstadoComprobante.ACEPTADO_CON_OBSERVACIONES;
        }
        if (valor > RECHAZO_HASTA) {
            return EstadoComprobante.ACEPTADO_CON_OBSERVACIONES;
        }
        return valor >= RECHAZO_DESDE ? EstadoComprobante.RECHAZADO : EstadoComprobante.ERROR_ENVIO;
    }
}
