package com.qt.infrastructure.sunat;

import java.net.URI;
import java.util.Optional;

/** Servicios web de SUNAT. Beta no ofrece la consulta de constancias. */
public enum AmbienteSunat {
    BETA("https://e-beta.sunat.gob.pe/ol-ti-itcpfegem-beta/billService", null),
    PRODUCCION("https://e-factura.sunat.gob.pe/ol-ti-itcpfegem/billService",
            "https://e-factura.sunat.gob.pe/ol-it-wsconscpegem/billConsultService");

    private final String urlEnvio;
    private final String urlConsulta;

    AmbienteSunat(String urlEnvio, String urlConsulta) {
        this.urlEnvio = urlEnvio;
        this.urlConsulta = urlConsulta;
    }

    public URI urlEnvio() {
        return URI.create(urlEnvio);
    }

    public Optional<URI> urlConsulta() {
        return Optional.ofNullable(urlConsulta).map(URI::create);
    }
}
