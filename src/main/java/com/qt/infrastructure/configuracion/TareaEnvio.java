package com.qt.infrastructure.configuracion;

import com.qt.application.EnviarPendientes;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/** Envía periódicamente a SUNAT lo que quedó pendiente. */
@ApplicationScoped
public class TareaEnvio {

    private static final Logger LOG = Logger.getLogger(TareaEnvio.class);

    private final EnviarPendientes enviarPendientes;
    private final int lote;

    public TareaEnvio(EnviarPendientes enviarPendientes, @ConfigProperty(name = "sunat.envio.lote") int lote) {
        this.enviarPendientes = enviarPendientes;
        this.lote = lote;
    }

    // SKIP: si una ronda tarda más que el intervalo, no se apila otra encima.
    @Scheduled(every = "{sunat.envio.cada}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void enviar() {
        int atendidos = enviarPendientes.ejecutar(lote);
        if (atendidos > 0) {
            LOG.infof("Comprobantes atendidos en el envío a SUNAT: %d", atendidos);
        }
    }
}
