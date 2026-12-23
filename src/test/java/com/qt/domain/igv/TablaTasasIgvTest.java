package com.qt.domain.igv;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.qt.domain.ReglaNegocioException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TablaTasasIgvTest {

    private static final RegimenIgv MYPE = RegimenIgv.MYPE_RESTAURANTES_HOTELES;

    private final TablaTasasIgv tabla = new TablaTasasIgv(List.of(
            vigencia(RegimenIgv.GENERAL, "2026-01-01", "2026-12-31", "15.5", "2.5"),
            vigencia(RegimenIgv.GENERAL, "2027-01-01", null, "15", "3"),
            vigencia(MYPE, "2026-01-01", "2026-12-31", "8", "2.5"),
            vigencia(MYPE, "2027-01-01", "2027-12-31", "12", "3")));

    @Test
    void laTasaCambiaElDiaQueEmpiezaLaNuevaVigencia() {
        assertEquals(new BigDecimal("10.5"), tabla.vigente(MYPE, LocalDate.of(2026, 12, 31)).total());
        assertEquals(new BigDecimal("15"), tabla.vigente(MYPE, LocalDate.of(2027, 1, 1)).total());
    }

    @Test
    void laTasaGeneralSigueSiendo18AunqueCambieSuReparto() {
        assertEquals(0, new BigDecimal("18").compareTo(tabla.vigente(RegimenIgv.GENERAL, LocalDate.of(2026, 6, 1)).total()));
        assertEquals(0, new BigDecimal("18").compareTo(tabla.vigente(RegimenIgv.GENERAL, LocalDate.of(2027, 6, 1)).total()));
    }

    @Test
    void sinTasaConfiguradaNoSeAdivina() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class, () -> tabla.vigente(MYPE, LocalDate.of(2028, 1, 1)));
        assertEquals("TASA_NO_CONFIGURADA", error.codigo());
    }

    @Test
    void rechazaUnaVigenciaQueSeCruza() {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class,
                () -> tabla.validarNueva(vigencia(MYPE, "2027-06-01", null, "8", "3")));
        assertEquals("VIGENCIA_CRUZADA", error.codigo());
    }

    @Test
    void permiteCorregirLaTasaDeUnaVigenciaExistente() {
        // Caso real: el Congreso prorroga la tasa reducida y hay que corregir la fila de 2027.
        assertDoesNotThrow(() -> tabla.validarNueva(vigencia(MYPE, "2027-01-01", "2027-12-31", "8", "3")));
    }

    @Test
    void permiteUnaVigenciaPosterior() {
        assertDoesNotThrow(() -> tabla.validarNueva(vigencia(MYPE, "2028-01-01", null, "14.5", "3.5")));
    }

    private static VigenciaTasa vigencia(RegimenIgv regimen, String desde, String hasta, String igv, String ipm) {
        return new VigenciaTasa(regimen, LocalDate.parse(desde), hasta == null ? null : LocalDate.parse(hasta),
                new TasaIgv(new BigDecimal(igv), new BigDecimal(ipm)));
    }
}
