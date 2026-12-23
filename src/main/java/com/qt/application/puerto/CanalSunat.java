package com.qt.application.puerto;

import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.emisor.Ruc;
import java.util.Optional;

/** Envío de comprobantes a SUNAT. */
public interface CanalSunat {

    /**
     * Envía un comprobante y devuelve la respuesta de SUNAT, sea aceptación, rechazo o envío no admitido.
     *
     * @param credencial vacía si no se registró; en beta no hace falta
     * @throws SunatNoDisponibleException si conviene reintentar más tarde
     */
    RespuestaSunat enviar(Ruc ruc, NumeroComprobante numero, byte[] xmlFirmado, Optional<CredencialSol> credencial);

    /** Recupera la constancia de un comprobante ya informado. Vacío si no existe o el ambiente no ofrece la consulta. */
    Optional<RespuestaSunat> consultar(Ruc ruc, NumeroComprobante numero, Optional<CredencialSol> credencial);
}
