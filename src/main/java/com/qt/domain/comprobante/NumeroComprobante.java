package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;

/** Tipo, serie y correlativo: identifica un comprobante dentro de un RUC. */
public record NumeroComprobante(TipoComprobante tipo, String serie, int correlativo) {

    public static final int CORRELATIVO_MAXIMO = 99_999_999;

    public NumeroComprobante {
        validarSerie(tipo, serie);
        if (correlativo < 1 || correlativo > CORRELATIVO_MAXIMO) {
            throw new ReglaNegocioException("CORRELATIVO_INVALIDO", "El correlativo debe estar entre 1 y " + CORRELATIVO_MAXIMO);
        }
    }

    /** Las series electrónicas tienen 4 caracteres: F___ para facturas y B___ para boletas. */
    public static void validarSerie(TipoComprobante tipo, String serie) {
        if (serie == null || !serie.matches(tipo.prefijoSerie() + "[A-Z0-9]{3}")) {
            throw new ReglaNegocioException("SERIE_INVALIDA",
                    "La serie de " + tipo + " debe empezar con " + tipo.prefijoSerie() + " y tener 4 caracteres: " + serie);
        }
    }

    /** Formato de SUNAT, sin ceros a la izquierda: F001-1. */
    @Override
    public String toString() {
        return serie + "-" + correlativo;
    }
}
