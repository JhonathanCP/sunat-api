package com.qt.application.puerto;

import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.Totales;
import com.qt.domain.emisor.Ruc;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Comprobante guardado, con su situación frente a SUNAT. */
public record ComprobanteRegistrado(
        UUID id,
        Ruc ruc,
        NumeroComprobante numero,
        LocalDateTime emision,
        Moneda moneda,
        Adquirente adquirente,
        BigDecimal tasaIgv,
        Totales totales,
        String hashFirma,
        String huellaSolicitud,
        EstadoComprobante estado,
        String codigoSunat,
        String descripcionSunat,
        List<String> observacionesSunat,
        int intentos) {

    /** Texto del código QR de la representación impresa. */
    public String contenidoQr() {
        return String.join("|",
                ruc.valor(),
                numero.tipo().codigo(),
                numero.serie(),
                String.valueOf(numero.correlativo()),
                totales.igv().toPlainString(),
                totales.total().toPlainString(),
                emision.toLocalDate().toString(),
                adquirente.tipoDocumento().codigo(),
                adquirente.numeroDocumento(),
                hashFirma);
    }
}
