package com.qt.infrastructure.sunat;

import com.qt.application.puerto.CertificadoDigital;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;

/** Certificado autofirmado que se genera al ejecutar las pruebas: nunca hay un .p12 en el repositorio. */
public final class CertificadoDePrueba {

    public static final String CLAVE = "clave-de-prueba";

    private static final String ALIAS = "prueba";
    private static byte[] generado;

    private CertificadoDePrueba() {
    }

    public static CertificadoDigital crear() {
        try {
            KeyStore almacen = KeyStore.getInstance("PKCS12");
            almacen.load(new ByteArrayInputStream(pkcs12()), CLAVE.toCharArray());
            return new CertificadoDigital((PrivateKey) almacen.getKey(ALIAS, CLAVE.toCharArray()),
                    (X509Certificate) almacen.getCertificate(ALIAS));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static synchronized byte[] pkcs12() {
        if (generado == null) {
            generado = generar();
        }
        return generado.clone();
    }

    private static byte[] generar() {
        try {
            Path carpeta = Files.createTempDirectory("certificado-de-prueba");
            Path archivo = carpeta.resolve("prueba.p12");
            Path bitacora = carpeta.resolve("keytool.log");
            try {
                Process keytool = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                        "-genkeypair", "-alias", ALIAS, "-keyalg", "RSA", "-keysize", "2048", "-sigalg", "SHA256withRSA",
                        "-validity", "365", "-dname", "CN=Empresa de Prueba, OU=20000000001, C=PE",
                        "-storetype", "PKCS12", "-keystore", archivo.toString(), "-storepass", CLAVE, "-keypass", CLAVE)
                        .redirectErrorStream(true)
                        .redirectOutput(bitacora.toFile())
                        .start();
                if (keytool.waitFor() != 0) {
                    throw new IllegalStateException("keytool falló: " + Files.readString(bitacora, StandardCharsets.UTF_8));
                }
                return Files.readAllBytes(archivo);
            } finally {
                Files.deleteIfExists(archivo);
                Files.deleteIfExists(bitacora);
                Files.deleteIfExists(carpeta);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
