package com.qt.application.puerto;

/** Abre un archivo PKCS#12 (.p12 o .pfx). */
public interface LectorCertificado {

    /** Lanza {@code ReglaNegocioException} si el archivo o su clave no son válidos. */
    CertificadoDigital abrir(byte[] pkcs12, String clave);
}
