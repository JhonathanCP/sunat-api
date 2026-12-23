package com.qt.application;

import com.qt.application.puerto.TasaIgvRepository;
import com.qt.domain.igv.TablaTasasIgv;
import com.qt.domain.igv.VigenciaTasa;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/** Tasas de IGV configurables. Cambiarlas no altera los comprobantes ya emitidos. */
@ApplicationScoped
public class AdministrarTasas {

    private final TasaIgvRepository tasas;

    public AdministrarTasas(TasaIgvRepository tasas) {
        this.tasas = tasas;
    }

    public TablaTasasIgv listar() {
        return tasas.cargar();
    }

    @Transactional
    public void guardar(VigenciaTasa vigencia) {
        tasas.cargar().validarNueva(vigencia);
        tasas.guardar(vigencia);
    }
}
