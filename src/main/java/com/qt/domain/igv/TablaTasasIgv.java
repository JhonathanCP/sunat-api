package com.qt.domain.igv;

import com.qt.domain.ReglaNegocioException;
import java.time.LocalDate;
import java.util.List;

/** Tasas configuradas. Resuelve la que corresponde a un régimen en una fecha de emisión. */
public record TablaTasasIgv(List<VigenciaTasa> vigencias) {

    public TablaTasasIgv {
        vigencias = List.copyOf(vigencias);
    }

    public TasaIgv vigente(RegimenIgv regimen, LocalDate fecha) {
        return vigencias.stream()
                .filter(vigencia -> vigencia.regimen() == regimen && vigencia.incluye(fecha))
                .findFirst()
                .map(VigenciaTasa::tasa)
                .orElseThrow(() -> new ReglaNegocioException(
                        "TASA_NO_CONFIGURADA", "No hay tasa de IGV configurada para " + regimen + " al " + fecha));
    }

    /** Comprueba que la vigencia nueva no se cruce con otra. Reemplazar la misma vigencia sí se permite. */
    public void validarNueva(VigenciaTasa nueva) {
        vigencias.stream()
                .filter(vigencia -> !vigencia.esLaMismaQue(nueva) && vigencia.seCruzaCon(nueva))
                .findFirst()
                .ifPresent(cruce -> {
                    throw new ReglaNegocioException("VIGENCIA_CRUZADA",
                            "Ya hay una tasa de " + cruce.regimen() + " desde " + cruce.desde()
                                    + ". Cierra primero esa vigencia con una fecha final");
                });
    }
}
