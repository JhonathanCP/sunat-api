package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.emisor.Ruc;

/** Serie habilitada para un RUC. Con {@code ultimoNumero} 0, el primer comprobante será el 1. */
public record SerieRegistrada(Ruc ruc, TipoComprobante tipo, String serie, int ultimoNumero) {

    public SerieRegistrada {
        NumeroComprobante.validarSerie(tipo, serie);
        if (ultimoNumero < 0 || ultimoNumero > NumeroComprobante.CORRELATIVO_MAXIMO) {
            throw new ReglaNegocioException("CORRELATIVO_INVALIDO", "El último número usado no es válido: " + ultimoNumero);
        }
    }

    public NumeroComprobante siguiente() {
        return new NumeroComprobante(tipo, serie, ultimoNumero + 1);
    }
}
