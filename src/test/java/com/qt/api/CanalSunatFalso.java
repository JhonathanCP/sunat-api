package com.qt.api;

import com.qt.application.puerto.CanalSunat;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.SunatNoDisponibleException;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.emisor.Ruc;
import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Optional;

/** Reemplaza a SUNAT en las pruebas: acepta todo, salvo que se le indique que está caída. */
@Mock
@ApplicationScoped
public class CanalSunatFalso implements CanalSunat {

    static final byte[] CONSTANCIA = {'P', 'K', 3, 4};

    private volatile boolean caida;

    /** Con método y no con campo: la prueba recibe un proxy. */
    void simularCaida(boolean activa) {
        this.caida = activa;
    }

    @Override
    public RespuestaSunat enviar(Ruc ruc, NumeroComprobante numero, byte[] xmlFirmado, Optional<CredencialSol> credencial) {
        if (caida) {
            throw new SunatNoDisponibleException("SUNAT no responde (simulado)");
        }
        return new RespuestaSunat("0", "El comprobante " + numero + " ha sido aceptado", List.of(), CONSTANCIA);
    }

    @Override
    public Optional<RespuestaSunat> consultar(Ruc ruc, NumeroComprobante numero, Optional<CredencialSol> credencial) {
        return Optional.empty();
    }
}
