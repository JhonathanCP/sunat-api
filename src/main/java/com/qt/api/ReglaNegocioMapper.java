package com.qt.api;

import com.qt.domain.ReglaNegocioException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Set;

@Provider
public class ReglaNegocioMapper implements ExceptionMapper<ReglaNegocioException> {

    private static final int CONFLICTO = 409;
    private static final int NO_PROCESABLE = 422;

    /** Chocan con algo que ya existe; el resto son datos que no se pueden procesar. */
    private static final Set<String> CONFLICTOS =
            Set.of("CLAVE_REUTILIZADA", "SERIE_DUPLICADA", "NO_REENVIABLE", "VIGENCIA_CRUZADA");

    @Override
    public Response toResponse(ReglaNegocioException error) {
        return Response.status(CONFLICTOS.contains(error.codigo()) ? CONFLICTO : NO_PROCESABLE)
                .type(MediaType.APPLICATION_JSON)
                .entity(new ErrorApi(error.codigo(), error.getMessage()))
                .build();
    }
}
