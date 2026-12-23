package com.qt.infrastructure.persistencia;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.LectorCertificado;
import com.qt.domain.ReglaNegocioException;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;

@ApplicationScoped
public class LectorPkcs12 implements LectorCertificado {

    private static final String CODIGO = "CERTIFICADO_ILEGIBLE";

    @Override
    public CertificadoDigital abrir(byte[] pkcs12, String clave) {
        try {
            KeyStore almacen = KeyStore.getInstance("PKCS12");
            almacen.load(new ByteArrayInputStream(pkcs12), clave.toCharArray());
            for (String alias : Collections.list(almacen.aliases())) {
                if (almacen.isKeyEntry(alias)
                        && almacen.getKey(alias, clave.toCharArray()) instanceof PrivateKey privada
                        && almacen.getCertificate(alias) instanceof X509Certificate certificado) {
                    return new CertificadoDigital(privada, certificado);
                }
            }
        } catch (GeneralSecurityException | IOException e) {
            // Sin la causa: su detalle no le sirve al cliente y podría revelar datos del archivo.
            throw new ReglaNegocioException(CODIGO, "No se pudo abrir el certificado: revisa el archivo y su clave");
        }
        throw new ReglaNegocioException(CODIGO, "El archivo no contiene una clave privada con su certificado");
    }
}
