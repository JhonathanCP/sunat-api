package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;

/** Catálogo N.° 06 de SUNAT: documento de identidad del cliente. */
public enum TipoDocumento {
    SIN_DOCUMENTO("-", "-"),
    DNI("1", "\\d{8}"),
    CARNET_EXTRANJERIA("4", "[A-Za-z0-9-]{1,15}"),
    RUC("6", "\\d{11}"),
    PASAPORTE("7", "[A-Za-z0-9-]{1,15}");

    private final String codigo;
    private final String formato;

    TipoDocumento(String codigo, String formato) {
        this.codigo = codigo;
        this.formato = formato;
    }

    public static TipoDocumento deCodigo(String codigo) {
        for (TipoDocumento tipo : values()) {
            if (tipo.codigo.equals(codigo)) {
                return tipo;
            }
        }
        throw new ReglaNegocioException("DOCUMENTO_NO_SOPORTADO", "Tipo de documento no soportado: " + codigo);
    }

    public String codigo() {
        return codigo;
    }

    boolean admite(String numero) {
        return numero != null && numero.matches(formato);
    }
}
