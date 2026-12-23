package com.qt.infrastructure.sunat;

import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Afectacion;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.Item;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.comprobante.TipoDocumento;
import com.qt.domain.emisor.Direccion;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.TasaIgv;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Comprobantes de ejemplo con IGV 18 % (15.50 + 2.50). */
final class DatosDePrueba {

    static final Ruc RUC = new Ruc("20000000001");

    private DatosDePrueba() {
    }

    static Emisor emisor(String nombreComercial) {
        return new Emisor(RUC, "PICANTERÍA ÑUSTA S.A.C.", nombreComercial,
                new Direccion("230101", "TACNA", "TACNA", "TACNA", "Av. Bolognesi 123", "0000"), List.of());
    }

    static Comprobante factura(Item... items) {
        return comprobante(new NumeroComprobante(TipoComprobante.FACTURA, "F001", 1),
                new Adquirente(TipoDocumento.RUC, "20100070970", "CLIENTE S.A."), items);
    }

    static Comprobante boleta(Item... items) {
        return comprobante(new NumeroComprobante(TipoComprobante.BOLETA, "B001", 25), Adquirente.clientesVarios(), items);
    }

    static Item item(String codigo, String descripcion, String cantidad, String precio, Afectacion afectacion) {
        return new Item(codigo, descripcion, "NIU", new BigDecimal(cantidad), new BigDecimal(precio), afectacion);
    }

    private static Comprobante comprobante(NumeroComprobante numero, Adquirente adquirente, Item... items) {
        return Comprobante.emitir(RUC, numero, LocalDateTime.of(2026, 3, 5, 9, 7, 0), Moneda.PEN, adquirente,
                new TasaIgv(new BigDecimal("15.50"), new BigDecimal("2.50")), List.of(items));
    }
}
