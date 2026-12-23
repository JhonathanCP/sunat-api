package com.qt.application.puerto;

import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.emisor.Ruc;
import java.util.UUID;

/** Comprobante tomado para enviar. {@code intentos} ya cuenta el intento en curso. */
public record EnvioPendiente(UUID id, Ruc ruc, NumeroComprobante numero, byte[] xmlFirmado, int intentos) {
}
