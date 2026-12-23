package com.qt.domain.igv;

import com.qt.domain.ReglaNegocioException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Tasa que se consigna en el comprobante: IGV más Impuesto de Promoción
 * Municipal (IPM), ambos en porcentaje. SUNAT recibe solo la suma.
 */
public record TasaIgv(BigDecimal igv, BigDecimal ipm) {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final int DECIMALES_FACTOR = 6;

    public TasaIgv {
        if (igv == null || ipm == null || igv.signum() <= 0 || ipm.signum() < 0 || igv.add(ipm).compareTo(CIEN) >= 0) {
            throw new ReglaNegocioException("TASA_INVALIDA", "La tasa de IGV debe ser mayor que 0 y, sumada al IPM, menor que 100");
        }
    }

    public BigDecimal total() {
        return igv.add(ipm);
    }

    /** Divisor para separar el IGV de un importe que ya lo incluye: 1.15 para 15 %. */
    public BigDecimal factor() {
        return BigDecimal.ONE.add(total().divide(CIEN, DECIMALES_FACTOR, RoundingMode.HALF_UP));
    }
}
