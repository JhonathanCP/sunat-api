package com.qt.domain.emisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.igv.RegimenIgv;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmisorTest {

    private static final Direccion DIRECCION = new Direccion("230101", "TACNA", "TACNA", "TACNA", "AV. DE PRUEBA 123", "0000");

    @Test
    void aceptaRucConDigitoVerificadorCorrecto() {
        assertEquals("20100070970", new Ruc("20100070970").valor());
        assertEquals("20000000001", new Ruc("20000000001").valor());
    }

    @Test
    void rechazaRucConDigitoVerificadorIncorrecto() {
        assertThrows(ReglaNegocioException.class, () -> new Ruc("20100070971"));
        assertThrows(ReglaNegocioException.class, () -> new Ruc("2010007097"));
        assertThrows(ReglaNegocioException.class, () -> new Ruc(null));
    }

    @Test
    void rigeElUltimoRegimenQueYaEmpezo() {
        // Un MYPE que pierde los requisitos vuelve a la tasa general desde el mes siguiente.
        Emisor emisor = emisor(List.of(
                new RegimenAsignado(RegimenIgv.GENERAL, LocalDate.of(2027, 5, 1)),
                new RegimenAsignado(RegimenIgv.MYPE_RESTAURANTES_HOTELES, LocalDate.of(2027, 1, 1))));

        assertEquals(RegimenIgv.MYPE_RESTAURANTES_HOTELES, emisor.regimenEn(LocalDate.of(2027, 4, 30)));
        assertEquals(RegimenIgv.GENERAL, emisor.regimenEn(LocalDate.of(2027, 5, 1)));
    }

    @Test
    void sinRegimenAsignadoNoSePuedeEmitir() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> emisor(List.of()).regimenEn(LocalDate.of(2027, 1, 1)));
        assertEquals("REGIMEN_NO_ASIGNADO", error.codigo());
    }

    private static Emisor emisor(List<RegimenAsignado> regimenes) {
        return new Emisor(new Ruc("20000000001"), "RESTAURANTE DE PRUEBA S.A.C.", null, DIRECCION, regimenes);
    }
}
