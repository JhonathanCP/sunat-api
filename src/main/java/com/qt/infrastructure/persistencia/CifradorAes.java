package com.qt.infrastructure.persistencia;

import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * AES-256-GCM. El resultado es el IV (12 bytes) seguido del texto cifrado con su tag. El contexto se
 * autentica sin guardarse: descifrar con otro contexto falla.
 */
@ApplicationScoped
public class CifradorAes {

    private static final String ALGORITMO = "AES/GCM/NoPadding";
    private static final int BYTES_CLAVE = 32;
    private static final int BYTES_IV = 12;
    private static final int BITS_TAG = 128;

    private final SecretKeySpec clave;
    private final SecureRandom azar = new SecureRandom();

    public CifradorAes(@ConfigProperty(name = "sunat.clave-cifrado") String claveBase64) {
        this.clave = new SecretKeySpec(decodificar(claveBase64), "AES");
    }

    public byte[] cifrar(byte[] datos, String contexto) {
        // Un IV nuevo cada vez: repetirlo con la misma clave rompe GCM.
        byte[] iv = new byte[BYTES_IV];
        azar.nextBytes(iv);
        try {
            byte[] cifrado = cifrador(Cipher.ENCRYPT_MODE, iv, contexto).doFinal(datos);
            byte[] resultado = Arrays.copyOf(iv, BYTES_IV + cifrado.length);
            System.arraycopy(cifrado, 0, resultado, BYTES_IV, cifrado.length);
            return resultado;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar", e);
        }
    }

    public byte[] descifrar(byte[] datos, String contexto) {
        try {
            byte[] iv = Arrays.copyOf(datos, BYTES_IV);
            return cifrador(Cipher.DECRYPT_MODE, iv, contexto).doFinal(datos, BYTES_IV, datos.length - BYTES_IV);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo descifrar: la clave de cifrado o el contexto no corresponden", e);
        }
    }

    private Cipher cifrador(int modo, byte[] iv, String contexto) throws GeneralSecurityException {
        Cipher cifrador = Cipher.getInstance(ALGORITMO);
        cifrador.init(modo, clave, new GCMParameterSpec(BITS_TAG, iv));
        cifrador.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
        return cifrador;
    }

    private static byte[] decodificar(String claveBase64) {
        String mensaje = "sunat.clave-cifrado (SUNAT_CLAVE_CIFRADO) debe ser una clave de 32 bytes en Base64";
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(claveBase64.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(mensaje, e);
        }
        if (bytes.length != BYTES_CLAVE) {
            throw new IllegalStateException(mensaje);
        }
        return bytes;
    }
}
