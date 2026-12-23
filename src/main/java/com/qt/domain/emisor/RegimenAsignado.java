package com.qt.domain.emisor;

import com.qt.domain.igv.RegimenIgv;
import java.time.LocalDate;

/** Régimen de IGV de un emisor a partir de una fecha. */
public record RegimenAsignado(RegimenIgv regimen, LocalDate desde) {
}
