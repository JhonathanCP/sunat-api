package com.qt.application.puerto;

import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Instant;

/** Certificado con el que un emisor firma, junto con su clave privada. */
public record CertificadoDigital(PrivateKey clavePrivada, X509Certificate certificado) {

    public Instant vence() {
        return certificado.getNotAfter().toInstant();
    }

    public boolean vigenteEn(Instant momento) {
        return !momento.isBefore(certificado.getNotBefore().toInstant()) && !momento.isAfter(vence());
    }

    @Override
    public String toString() {
        return "CertificadoDigital[" + certificado.getSubjectX500Principal() + "]";
    }
}
