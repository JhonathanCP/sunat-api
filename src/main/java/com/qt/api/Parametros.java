package com.qt.api;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.DateTimeException;
import java.util.function.Function;

/**
 * Convierte parámetros de la ruta. Se reciben como texto porque, si JAX-RS no puede
 * convertirlos por su cuenta, responde 404 en lugar de 400.
 */
final class Parametros {

    private Parametros() {
    }

    static <T> T leer(String valor, Function<String, T> conversion) {
        try {
            return conversion.apply(valor);
        } catch (IllegalArgumentException | DateTimeException e) {
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(new ErrorApi("PARAMETRO_INVALIDO", "El valor no es válido: " + valor))
                    .build());
        }
    }
}
