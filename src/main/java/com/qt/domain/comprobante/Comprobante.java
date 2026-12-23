package com.qt.domain.comprobante;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.TasaIgv;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Factura o boleta de venta al contado, con sus importes ya calculados. */
public record Comprobante(
        UUID id,
        Ruc ruc,
        NumeroComprobante numero,
        LocalDateTime emision,
        Moneda moneda,
        Adquirente adquirente,
        TasaIgv tasa,
        List<Linea> lineas,
        Totales totales) {

    private static final int LINEAS_MAXIMAS = 999;

    public Comprobante {
        lineas = List.copyOf(lineas);
    }

    public static Comprobante emitir(Ruc ruc, NumeroComprobante numero, LocalDateTime emision, Moneda moneda,
            Adquirente adquirente, TasaIgv tasa, List<Item> items) {
        if (items.isEmpty() || items.size() > LINEAS_MAXIMAS) {
            throw new ReglaNegocioException("ITEMS_INVALIDOS", "El comprobante debe tener entre 1 y 999 ítems");
        }
        if (numero.tipo() == TipoComprobante.FACTURA && adquirente.tipoDocumento() != TipoDocumento.RUC) {
            throw new ReglaNegocioException("FACTURA_SIN_RUC", "La factura solo se emite a un cliente con RUC");
        }
        List<Linea> lineas = items.stream().map(item -> Linea.calcular(item, tasa)).toList();
        return new Comprobante(UUID.randomUUID(), ruc, numero, emision, moneda, adquirente, tasa, lineas, Totales.de(lineas));
    }

    /** Nombre que SUNAT exige para el XML y el ZIP, sin extensión: RUC-TIPO-SERIE-CORRELATIVO. */
    public String nombreArchivo() {
        return nombreArchivo(ruc, numero);
    }

    public static String nombreArchivo(Ruc ruc, NumeroComprobante numero) {
        return ruc + "-" + numero.tipo().codigo() + "-" + numero;
    }
}
