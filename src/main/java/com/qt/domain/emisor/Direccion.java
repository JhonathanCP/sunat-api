package com.qt.domain.emisor;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.Texto;

/** Domicilio fiscal. El código de establecimiento es "0000" cuando no se emite desde un local anexo. */
public record Direccion(
        String ubigeo,
        String departamento,
        String provincia,
        String distrito,
        String detalle,
        String codigoEstablecimiento) {

    private static final int NOMBRE_MAXIMO = 30;
    private static final int DETALLE_MINIMO = 3;
    private static final int DETALLE_MAXIMO = 200;

    public Direccion {
        if (ubigeo == null || !ubigeo.matches("\\d{6}")) {
            throw new ReglaNegocioException("UBIGEO_INVALIDO", "El ubigeo debe tener 6 dígitos");
        }
        if (codigoEstablecimiento == null || !codigoEstablecimiento.matches("\\d{4}")) {
            throw new ReglaNegocioException("ESTABLECIMIENTO_INVALIDO", "El código de establecimiento debe tener 4 dígitos");
        }
        departamento = Texto.exigir("departamento", departamento, 1, NOMBRE_MAXIMO);
        provincia = Texto.exigir("provincia", provincia, 1, NOMBRE_MAXIMO);
        distrito = Texto.exigir("distrito", distrito, 1, NOMBRE_MAXIMO);
        detalle = Texto.exigir("dirección", detalle, DETALLE_MINIMO, DETALLE_MAXIMO);
    }
}
