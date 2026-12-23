package com.qt.application.puerto;

import com.qt.domain.igv.TablaTasasIgv;
import com.qt.domain.igv.VigenciaTasa;

public interface TasaIgvRepository {

    TablaTasasIgv cargar();

    /** Crea la vigencia o reemplaza la del mismo régimen y fecha inicial. */
    void guardar(VigenciaTasa vigencia);
}
