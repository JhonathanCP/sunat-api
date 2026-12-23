package com.qt.infrastructure.persistencia;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class CifradorAesTest {

    private static final String RUC = "20000000001";
    private static final byte[] SECRETO = "clave-sol-de-prueba".getBytes(StandardCharsets.UTF_8);

    private final CifradorAes cifrador = new CifradorAes(Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void descifraLoQueCifro() {
        byte[] cifrado = cifrador.cifrar(SECRETO, RUC);

        assertArrayEquals(SECRETO, cifrador.descifrar(cifrado, RUC));
    }

    @Test
    void usaUnIvDistintoCadaVez() {
        byte[] primero = cifrador.cifrar(SECRETO, RUC);
        byte[] segundo = cifrador.cifrar(SECRETO, RUC);

        assertFalse(Arrays.equals(Arrays.copyOf(primero, 12), Arrays.copyOf(segundo, 12)));
        assertFalse(Arrays.equals(primero, segundo));
    }

    @Test
    void noDescifraConOtroContexto() {
        byte[] cifrado = cifrador.cifrar(SECRETO, RUC);

        assertThrows(IllegalStateException.class, () -> cifrador.descifrar(cifrado, "20100070970"));
    }

    @Test
    void rechazaUnaClaveQueNoEsDe32Bytes() {
        String corta = Base64.getEncoder().encodeToString(new byte[16]);

        assertThrows(IllegalStateException.class, () -> new CifradorAes(corta));
    }
}
