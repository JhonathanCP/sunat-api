package com.qt.application;

import com.qt.application.puerto.CanalSunat;
import com.qt.application.puerto.ComprobanteRepository;
import com.qt.application.puerto.CredencialRepository;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.EnvioPendiente;
import com.qt.application.puerto.SunatNoDisponibleException;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

/**
 * Envía a SUNAT los comprobantes firmados. No abre una transacción durante la llamada:
 * cada comprobante se reserva, se envía y se actualiza por separado.
 */
@ApplicationScoped
public class EnviarPendientes {

    /** Mayor que el tiempo máximo de una llamada a SUNAT, para no enviar dos veces lo mismo. */
    static final Duration RESERVA = Duration.ofMinutes(3);
    static final Duration ESPERA_INICIAL = Duration.ofSeconds(30);
    static final Duration ESPERA_MAXIMA = Duration.ofHours(1);

    /** SUNAT ya tenía el comprobante: se perdió su respuesta en un envío anterior. */
    private static final Set<String> YA_INFORMADO = Set.of("1032", "1033");
    private static final int DUPLICACIONES_MAXIMAS = 7;

    private final ComprobanteRepository comprobantes;
    private final CredencialRepository credenciales;
    private final CanalSunat sunat;
    private final Clock reloj;

    public EnviarPendientes(ComprobanteRepository comprobantes, CredencialRepository credenciales, CanalSunat sunat, Clock reloj) {
        this.comprobantes = comprobantes;
        this.credenciales = credenciales;
        this.sunat = sunat;
        this.reloj = reloj;
    }

    /** Procesa hasta {@code maximo} comprobantes y devuelve cuántos atendió. */
    public int ejecutar(int maximo) {
        int atendidos = 0;
        while (atendidos < maximo) {
            Optional<EnvioPendiente> pendiente = comprobantes.tomarPendiente(reloj.instant(), RESERVA);
            if (pendiente.isEmpty()) {
                break;
            }
            enviar(pendiente.get());
            atendidos++;
        }
        return atendidos;
    }

    private void enviar(EnvioPendiente pendiente) {
        RespuestaSunat respuesta;
        try {
            respuesta = responderDeSunat(pendiente);
        } catch (SunatNoDisponibleException e) {
            comprobantes.reprogramar(pendiente.id(), reloj.instant().plus(espera(pendiente.intentos())), e.getMessage());
            return;
        }
        comprobantes.registrarRespuesta(pendiente.id(), respuesta.estado(), respuesta, reloj.instant());
    }

    private RespuestaSunat responderDeSunat(EnvioPendiente pendiente) {
        Optional<CredencialSol> credencial = credenciales.sol(pendiente.ruc());
        RespuestaSunat respuesta = sunat.enviar(pendiente.ruc(), pendiente.numero(), pendiente.xmlFirmado(), credencial);
        if (respuesta.estado() == EstadoComprobante.ERROR_ENVIO && YA_INFORMADO.contains(respuesta.codigo())) {
            return sunat.consultar(pendiente.ruc(), pendiente.numero(), credencial).orElse(respuesta);
        }
        return respuesta;
    }

    /** 30 s, 1 min, 2 min... hasta 1 hora. */
    static Duration espera(int intentos) {
        int duplicaciones = Math.min(Math.max(intentos - 1, 0), DUPLICACIONES_MAXIMAS);
        Duration espera = ESPERA_INICIAL.multipliedBy(1L << duplicaciones);
        return espera.compareTo(ESPERA_MAXIMA) > 0 ? ESPERA_MAXIMA : espera;
    }
}
