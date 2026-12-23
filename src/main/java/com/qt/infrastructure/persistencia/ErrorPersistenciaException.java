package com.qt.infrastructure.persistencia;

import java.sql.SQLException;

/** Fallo de la base de datos. No es una regla de negocio: la API lo responde como error interno. */
public class ErrorPersistenciaException extends RuntimeException {

    public ErrorPersistenciaException(SQLException causa) {
        super("Error de base de datos: " + causa.getMessage(), causa);
    }
}
