package com.qt.api;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/** Exige la cabecera {@code X-API-Key} en toda la API de negocio ({@code /v1}). */
@Provider
public class FiltroApiKey implements ContainerRequestFilter {

    private static final String CABECERA = "X-API-Key";

    private final byte[] esperada;

    public FiltroApiKey(@ConfigProperty(name = "sunat.api-key") String clave) {
        this.esperada = clave.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void filter(ContainerRequestContext peticion) {
        if (!protegida(peticion.getUriInfo().getPath()) || coincide(peticion.getHeaderString(CABECERA))) {
            return;
        }
        peticion.abortWith(Response.status(Response.Status.UNAUTHORIZED)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ErrorApi("NO_AUTORIZADO", "Falta la cabecera " + CABECERA + " o no es válida"))
                .build());
    }

    private static boolean protegida(String ruta) {
        // La ruta puede traer "/" inicial, y el primer segmento parámetros de matriz (v1;x=y): ninguno debe saltarse el filtro.
        String primerSegmento = ruta.replaceFirst("^/+", "").split("[/;]", 2)[0];
        return "v1".equals(primerSegmento);
    }

    private boolean coincide(String recibida) {
        // Comparación en tiempo constante, para no revelar la clave por lo que tarda.
        return recibida != null && MessageDigest.isEqual(esperada, recibida.getBytes(StandardCharsets.UTF_8));
    }
}
