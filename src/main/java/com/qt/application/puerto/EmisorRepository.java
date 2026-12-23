package com.qt.application.puerto;

import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.RegimenAsignado;
import com.qt.domain.emisor.Ruc;
import java.util.List;
import java.util.Optional;

public interface EmisorRepository {

    /** Crea el emisor o actualiza sus datos. No toca sus regímenes. */
    void guardar(Emisor emisor);

    /** Asigna un régimen; si ya había uno desde la misma fecha, lo reemplaza. */
    void asignarRegimen(Ruc ruc, RegimenAsignado regimen);

    Optional<Emisor> buscar(Ruc ruc);

    List<Emisor> listar();
}
