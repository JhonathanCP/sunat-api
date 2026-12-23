package com.qt.application.puerto;

import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.emisor.Ruc;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ComprobanteRepository {

    /** Guarda el comprobante como PENDIENTE_ENVIO, listo para enviarse de inmediato. */
    void registrar(Comprobante comprobante, XmlFirmado xml, String claveIdempotencia, String huellaSolicitud);

    Optional<ComprobanteRegistrado> buscar(UUID id);

    Optional<ComprobanteRegistrado> buscarPorClave(Ruc ruc, String claveIdempotencia);

    Optional<byte[]> xmlFirmado(UUID id);

    Optional<byte[]> constancia(UUID id);

    /**
     * Toma el siguiente comprobante por enviar y lo reserva: hasta que venza la reserva, ninguna
     * otra instancia lo toma. Si el proceso muere a mitad del envío, se reintenta al vencer.
     */
    Optional<EnvioPendiente> tomarPendiente(Instant ahora, Duration reserva);

    void registrarRespuesta(UUID id, EstadoComprobante estado, RespuestaSunat respuesta, Instant momento);

    void reprogramar(UUID id, Instant proximoIntento, String motivo);

    /** Devuelve a la cola un comprobante en ERROR_ENVIO. {@code false} si no estaba en ese estado. */
    boolean reabrir(UUID id, Instant ahora);
}
