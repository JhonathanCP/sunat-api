package com.qt.infrastructure.persistencia;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Lo mínimo de JDBC que comparten los repositorios: abrir, parametrizar, cerrar y traducir el error.
 * Dentro de una transacción, Agroal entrega siempre la misma conexión.
 */
final class Jdbc {

    interface Mapeo<T> {
        T leer(ResultSet fila) throws SQLException;
    }

    private final DataSource origen;

    Jdbc(DataSource origen) {
        this.origen = origen;
    }

    /** Primera fila del resultado, si la hay. */
    <T> Optional<T> uno(String sql, Mapeo<T> mapeo, Object... parametros) {
        return lista(sql, mapeo, parametros).stream().findFirst();
    }

    <T> List<T> lista(String sql, Mapeo<T> mapeo, Object... parametros) {
        try (Connection conexion = origen.getConnection();
                PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            asignar(conexion, sentencia, parametros);
            try (ResultSet filas = sentencia.executeQuery()) {
                List<T> resultado = new ArrayList<>();
                while (filas.next()) {
                    resultado.add(mapeo.leer(filas));
                }
                return resultado;
            }
        } catch (SQLException e) {
            throw new ErrorPersistenciaException(e);
        }
    }

    /** Devuelve cuántas filas afectó. */
    int ejecutar(String sql, Object... parametros) {
        try (Connection conexion = origen.getConnection();
                PreparedStatement sentencia = conexion.prepareStatement(sql)) {
            asignar(conexion, sentencia, parametros);
            return sentencia.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorPersistenciaException(e);
        }
    }

    private static void asignar(Connection conexion, PreparedStatement sentencia, Object[] parametros) throws SQLException {
        for (int i = 0; i < parametros.length; i++) {
            if (parametros[i] instanceof String[] textos) {
                sentencia.setArray(i + 1, conexion.createArrayOf("text", textos));
            } else {
                sentencia.setObject(i + 1, parametros[i]);
            }
        }
    }
}
