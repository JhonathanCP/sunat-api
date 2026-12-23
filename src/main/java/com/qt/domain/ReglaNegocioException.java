package com.qt.domain;

/**
 * Incumplimiento de una regla de negocio. El código es estable: lo usan los
 * clientes de la API para distinguir el motivo sin leer el mensaje.
 */
public class ReglaNegocioException extends RuntimeException {

    private final String codigo;

    public ReglaNegocioException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }
}
