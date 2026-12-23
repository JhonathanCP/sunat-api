package com.qt.domain.comprobante;

/** Catálogo N.° 07 de SUNAT (operaciones onerosas) con su tributo del catálogo N.° 05. */
public enum Afectacion {
    GRAVADO("10", "1000", "IGV", "VAT"),
    EXONERADO("20", "9997", "EXO", "VAT"),
    INAFECTO("30", "9998", "INA", "FRE");

    private final String codigo;
    private final String codigoTributo;
    private final String nombreTributo;
    private final String tipoTributo;

    Afectacion(String codigo, String codigoTributo, String nombreTributo, String tipoTributo) {
        this.codigo = codigo;
        this.codigoTributo = codigoTributo;
        this.nombreTributo = nombreTributo;
        this.tipoTributo = tipoTributo;
    }

    public String codigo() {
        return codigo;
    }

    public String codigoTributo() {
        return codigoTributo;
    }

    public String nombreTributo() {
        return nombreTributo;
    }

    /** Código internacional del tributo (UN/ECE 5153). */
    public String tipoTributo() {
        return tipoTributo;
    }
}
