package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.Texto;
import java.math.BigDecimal;

/**
 * Producto o servicio vendido. El precio unitario es el que paga el cliente, con
 * IGV incluido: así figura en la carta de un restaurante.
 */
public record Item(
        String codigo,
        String descripcion,
        String unidadMedida,
        BigDecimal cantidad,
        BigDecimal precioUnitario,
        Afectacion afectacion) {

    private static final int CODIGO_MAXIMO = 30;
    private static final int DESCRIPCION_MAXIMA = 500;
    private static final int DECIMALES_MAXIMOS = 10;

    public Item {
        codigo = Texto.normalizar(codigo).isEmpty() ? null : Texto.exigir("código", codigo, 1, CODIGO_MAXIMO);
        descripcion = Texto.exigir("descripción", descripcion, 1, DESCRIPCION_MAXIMA);
        if (unidadMedida == null || !unidadMedida.matches("[A-Z0-9]{1,3}")) {
            throw new ReglaNegocioException("UNIDAD_INVALIDA", "La unidad de medida no es válida: " + unidadMedida);
        }
        cantidad = positivo(cantidad, "cantidad");
        precioUnitario = positivo(precioUnitario, "precio unitario");
    }

    private static BigDecimal positivo(BigDecimal valor, String campo) {
        if (valor == null || valor.signum() <= 0) {
            throw new ReglaNegocioException("IMPORTE_INVALIDO", "El campo " + campo + " debe ser mayor que 0");
        }
        BigDecimal normalizado = valor.stripTrailingZeros();
        if (normalizado.scale() > DECIMALES_MAXIMOS) {
            throw new ReglaNegocioException("IMPORTE_INVALIDO", "El campo " + campo + " admite hasta 10 decimales");
        }
        return normalizado.scale() < 0 ? normalizado.setScale(0) : normalizado;
    }
}
