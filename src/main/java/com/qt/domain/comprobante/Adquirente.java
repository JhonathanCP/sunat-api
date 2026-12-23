package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.Texto;
import com.qt.domain.emisor.Ruc;

/** Cliente que recibe el comprobante. */
public record Adquirente(TipoDocumento tipoDocumento, String numeroDocumento, String nombre) {

    private static final int NOMBRE_MINIMO = 3;
    private static final int NOMBRE_MAXIMO = 1500;

    public Adquirente {
        if (!tipoDocumento.admite(numeroDocumento)) {
            throw new ReglaNegocioException("DOCUMENTO_INVALIDO", "El número de " + tipoDocumento + " no es válido: " + numeroDocumento);
        }
        if (tipoDocumento == TipoDocumento.RUC) {
            new Ruc(numeroDocumento);
        }
        nombre = Texto.exigir("nombre del cliente", nombre, NOMBRE_MINIMO, NOMBRE_MAXIMO);
    }

    /** Consumidor final que no se identifica. Solo sirve para boletas. */
    public static Adquirente clientesVarios() {
        return new Adquirente(TipoDocumento.SIN_DOCUMENTO, "-", "CLIENTES VARIOS");
    }

    public boolean estaIdentificado() {
        return tipoDocumento != TipoDocumento.SIN_DOCUMENTO;
    }
}
