package com.qt.application.puerto;

import com.qt.domain.emisor.Ruc;
import java.util.Optional;

/** Certificados y usuarios SOL de cada RUC. La implementación los guarda cifrados. */
public interface CredencialRepository {

    void guardarCertificado(Ruc ruc, byte[] pkcs12, String clave);

    void guardarSol(Ruc ruc, CredencialSol credencial);

    Optional<CertificadoDigital> certificado(Ruc ruc);

    Optional<CredencialSol> sol(Ruc ruc);
}
