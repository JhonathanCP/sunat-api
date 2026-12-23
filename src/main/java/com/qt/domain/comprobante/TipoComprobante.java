package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;

/** Catálogo N.° 01 de SUNAT, limitado a lo que el servicio emite hoy. */
public enum TipoComprobante {
    FACTURA("01", 'F'),
    BOLETA("03", 'B');

    private final String codigo;
    private final char prefijoSerie;

    TipoComprobante(String codigo, char prefijoSerie) {
        this.codigo = codigo;
        this.prefijoSerie = prefijoSerie;
    }

    public static TipoComprobante deCodigo(String codigo) {
        for (TipoComprobante tipo : values()) {
            if (tipo.codigo.equals(codigo)) {
                return tipo;
            }
        }
        throw new ReglaNegocioException("TIPO_NO_SOPORTADO", "Tipo de comprobante no soportado: " + codigo);
    }

    public String codigo() {
        return codigo;
    }

    public char prefijoSerie() {
        return prefijoSerie;
    }
}
