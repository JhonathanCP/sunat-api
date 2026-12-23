package com.qt.application.puerto;

/**
 * XML ya firmado y el resumen (DigestValue) que va impreso en el comprobante.
 * Los bytes se guardan y se envían tal cual: reformatearlos invalida la firma.
 */
public record XmlFirmado(byte[] contenido, String hash) {
}
