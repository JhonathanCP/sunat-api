package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.igv.TasaIgv;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Ítem con sus importes calculados. Se parte del importe que paga el cliente y se
 * le separa el IGV, de modo que la suma de las líneas siempre coincide con lo cobrado.
 */
public record Linea(Item item, BigDecimal valorUnitario, BigDecimal valorVenta, BigDecimal igv, BigDecimal importe) {

    private static final int DECIMALES_IMPORTE = 2;
    private static final int DECIMALES_UNITARIO = 10;

    static Linea calcular(Item item, TasaIgv tasa) {
        BigDecimal importe = item.cantidad().multiply(item.precioUnitario()).setScale(DECIMALES_IMPORTE, RoundingMode.HALF_UP);
        BigDecimal factor = item.afectacion() == Afectacion.GRAVADO ? tasa.factor() : BigDecimal.ONE;
        BigDecimal valorVenta = importe.divide(factor, DECIMALES_IMPORTE, RoundingMode.HALF_UP);
        if (valorVenta.signum() == 0) {
            throw new ReglaNegocioException("IMPORTE_INVALIDO", "El importe de la línea es menor que un céntimo: " + item.descripcion());
        }
        BigDecimal valorUnitario = item.precioUnitario().divide(factor, DECIMALES_UNITARIO, RoundingMode.HALF_UP);
        return new Linea(item, valorUnitario, valorVenta, importe.subtract(valorVenta), importe);
    }
}
