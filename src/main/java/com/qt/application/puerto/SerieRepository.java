package com.qt.application.puerto;

import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.emisor.Ruc;
import java.util.List;
import java.util.Optional;

/**
 * Numeración. Un correlativo no puede repetirse ni saltarse, así que se bloquea y
 * se consume en la misma transacción que guarda el comprobante.
 */
public interface SerieRepository {

    /** Devuelve {@code false} si la serie ya existía; en ese caso no la modifica. */
    boolean crear(SerieRegistrada serie);

    List<SerieRegistrada> listar(Ruc ruc);

    /** Lee la serie y la deja bloqueada hasta que termine la transacción. */
    Optional<SerieRegistrada> bloquear(Ruc ruc, TipoComprobante tipo, String serie);

    void consumir(Ruc ruc, NumeroComprobante numero);
}
