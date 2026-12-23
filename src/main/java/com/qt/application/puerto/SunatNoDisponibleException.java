package com.qt.application.puerto;

/** SUNAT no respondió o falló de su lado. El comprobante sigue siendo válido y se reintenta. */
public class SunatNoDisponibleException extends RuntimeException {

    public SunatNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public SunatNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
