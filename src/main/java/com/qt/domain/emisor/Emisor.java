package com.qt.domain.emisor;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.Texto;
import com.qt.domain.igv.RegimenIgv;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/** Empresa que emite comprobantes con su propio RUC. El servicio admite varias. */
public record Emisor(
        Ruc ruc,
        String razonSocial,
        String nombreComercial,
        Direccion direccion,
        List<RegimenAsignado> regimenes) {

    private static final int NOMBRE_MAXIMO = 1500;

    public Emisor {
        razonSocial = Texto.exigir("razón social", razonSocial, 1, NOMBRE_MAXIMO);
        nombreComercial = Texto.normalizar(nombreComercial).isEmpty()
                ? null
                : Texto.exigir("nombre comercial", nombreComercial, 1, NOMBRE_MAXIMO);
        regimenes = List.copyOf(regimenes);
    }

    /** El régimen que rige es el último asignado que ya empezó en esa fecha. */
    public RegimenIgv regimenEn(LocalDate fecha) {
        return regimenes.stream()
                .filter(asignado -> !asignado.desde().isAfter(fecha))
                .max(Comparator.comparing(RegimenAsignado::desde))
                .map(RegimenAsignado::regimen)
                .orElseThrow(() -> new ReglaNegocioException(
                        "REGIMEN_NO_ASIGNADO", "El emisor " + ruc + " no tiene régimen de IGV asignado al " + fecha));
    }
}
