package com.qt.domain.comprobante;

/** Situación del comprobante frente a SUNAT. */
public enum EstadoComprobante {
    /** Numerado y firmado; ya se puede entregar al cliente. Falta enviarlo a SUNAT. */
    PENDIENTE_ENVIO,
    ACEPTADO,
    /** Aceptado, pero SUNAT dejó observaciones que conviene corregir en los siguientes. */
    ACEPTADO_CON_OBSERVACIONES,
    /** SUNAT lo rechazó: no tiene validez y su número no se reutiliza. */
    RECHAZADO,
    /** SUNAT no admitió el envío (credenciales, nombre, formato). Necesita corrección y reenvío. */
    ERROR_ENVIO
}
