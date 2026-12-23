package com.qt.application;

import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Item;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.emisor.Ruc;
import java.util.List;

/** Pedido de emisión. No lleva número ni tasa de IGV: los resuelve el servicio. */
public record SolicitudEmision(
        Ruc ruc,
        TipoComprobante tipo,
        String serie,
        Moneda moneda,
        Adquirente adquirente,
        List<Item> items) {

    public SolicitudEmision {
        items = List.copyOf(items);
    }
}
