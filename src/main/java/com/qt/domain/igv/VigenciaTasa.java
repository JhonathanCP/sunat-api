package com.qt.domain.igv;

import com.qt.domain.ReglaNegocioException;
import java.time.LocalDate;

/** Tasa de un régimen entre dos fechas, ambas incluidas. Sin {@code hasta}, sigue vigente. */
public record VigenciaTasa(RegimenIgv regimen, LocalDate desde, LocalDate hasta, TasaIgv tasa) {

    public VigenciaTasa {
        if (hasta != null && hasta.isBefore(desde)) {
            throw new ReglaNegocioException("VIGENCIA_INVALIDA", "La fecha final no puede ser anterior a la inicial");
        }
    }

    public boolean incluye(LocalDate fecha) {
        return !fecha.isBefore(desde) && (hasta == null || !fecha.isAfter(hasta));
    }

    public boolean seCruzaCon(VigenciaTasa otra) {
        return regimen == otra.regimen
                && (otra.hasta == null || !desde.isAfter(otra.hasta))
                && (hasta == null || !otra.desde.isAfter(hasta));
    }

    /** Dos vigencias con el mismo régimen e inicio son la misma, aunque cambie la tasa. */
    public boolean esLaMismaQue(VigenciaTasa otra) {
        return regimen == otra.regimen && desde.equals(otra.desde);
    }
}
