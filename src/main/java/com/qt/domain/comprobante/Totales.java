package com.qt.domain.comprobante;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/** Totales del comprobante, con dos decimales. */
public record Totales(BigDecimal gravado, BigDecimal exonerado, BigDecimal inafecto, BigDecimal igv, BigDecimal total) {

    private static final BigDecimal CERO = new BigDecimal("0.00");

    static Totales de(List<Linea> lineas) {
        return new Totales(
                valorVenta(lineas, Afectacion.GRAVADO),
                valorVenta(lineas, Afectacion.EXONERADO),
                valorVenta(lineas, Afectacion.INAFECTO),
                sumar(lineas, Linea::igv),
                sumar(lineas, Linea::importe));
    }

    /** Total antes de impuestos. */
    public BigDecimal valorVenta() {
        return gravado.add(exonerado).add(inafecto);
    }

    public BigDecimal valorVenta(Afectacion afectacion) {
        return switch (afectacion) {
            case GRAVADO -> gravado;
            case EXONERADO -> exonerado;
            case INAFECTO -> inafecto;
        };
    }

    private static BigDecimal valorVenta(List<Linea> lineas, Afectacion afectacion) {
        return sumar(lineas.stream().filter(linea -> linea.item().afectacion() == afectacion).toList(), Linea::valorVenta);
    }

    private static BigDecimal sumar(List<Linea> lineas, Function<Linea, BigDecimal> importe) {
        return lineas.stream().map(importe).reduce(CERO, BigDecimal::add);
    }
}
