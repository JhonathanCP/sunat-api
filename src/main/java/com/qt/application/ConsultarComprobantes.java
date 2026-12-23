package com.qt.application;

import com.qt.application.puerto.ComprobanteRegistrado;
import com.qt.application.puerto.ComprobanteRepository;
import com.qt.domain.ReglaNegocioException;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/** Consulta de comprobantes emitidos y reenvío de los que SUNAT no admitió. */
@ApplicationScoped
public class ConsultarComprobantes {

    private final ComprobanteRepository comprobantes;
    private final Clock reloj;

    public ConsultarComprobantes(ComprobanteRepository comprobantes, Clock reloj) {
        this.comprobantes = comprobantes;
        this.reloj = reloj;
    }

    public Optional<ComprobanteRegistrado> buscar(UUID id) {
        return comprobantes.buscar(id);
    }

    public Optional<byte[]> xmlFirmado(UUID id) {
        return comprobantes.xmlFirmado(id);
    }

    public Optional<byte[]> constancia(UUID id) {
        return comprobantes.constancia(id);
    }

    /** Vuelve a poner en cola el mismo XML firmado, por ejemplo tras corregir la clave SOL. */
    public void reenviar(UUID id) {
        if (!comprobantes.reabrir(id, reloj.instant())) {
            throw new ReglaNegocioException("NO_REENVIABLE", "Solo se reenvía un comprobante en estado ERROR_ENVIO");
        }
    }
}
