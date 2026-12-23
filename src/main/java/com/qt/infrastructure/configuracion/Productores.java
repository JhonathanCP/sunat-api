package com.qt.infrastructure.configuracion;

import com.qt.application.ConfiguracionEmision;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/** Objetos que la aplicación recibe inyectados y que no son beans por sí mismos. */
@ApplicationScoped
public class Productores {

    /** La fecha de emisión es la de Perú, sin importar la zona horaria del servidor. */
    @Produces
    @Singleton
    Clock reloj() {
        return Clock.system(ZoneId.of("America/Lima"));
    }

    // Singleton y no ApplicationScoped: un record es final y no admite proxy.
    @Produces
    @Singleton
    ConfiguracionEmision configuracionEmision(
            @ConfigProperty(name = "sunat.boleta.monto-identificacion") BigDecimal boletaMontoIdentificacion) {
        return new ConfiguracionEmision(boletaMontoIdentificacion);
    }
}
