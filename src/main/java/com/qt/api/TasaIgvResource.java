package com.qt.api;

import com.qt.application.AdministrarTasas;
import com.qt.domain.igv.RegimenIgv;
import com.qt.domain.igv.TasaIgv;
import com.qt.domain.igv.VigenciaTasa;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Tasas de IGV por régimen y vigencia. */
@Path("/v1/tasas-igv")
@Produces(MediaType.APPLICATION_JSON)
public class TasaIgvResource {

    private final AdministrarTasas tasas;

    public TasaIgvResource(AdministrarTasas tasas) {
        this.tasas = tasas;
    }

    @GET
    public List<TasaVista> listar() {
        return tasas.listar().vigencias().stream().map(TasaIgvResource::vista).toList();
    }

    @PUT
    @Path("/{regimen}/{desde}")
    @Consumes(MediaType.APPLICATION_JSON)
    public TasaVista guardar(@PathParam("regimen") String regimen, @PathParam("desde") String desde,
            @NotNull @Valid DatosTasa datos) {
        VigenciaTasa vigencia = new VigenciaTasa(Parametros.leer(regimen, RegimenIgv::valueOf),
                Parametros.leer(desde, LocalDate::parse), datos.hasta(), new TasaIgv(datos.igv(), datos.ipm()));
        tasas.guardar(vigencia);
        return vista(vigencia);
    }

    private static TasaVista vista(VigenciaTasa vigencia) {
        TasaIgv tasa = vigencia.tasa();
        return new TasaVista(vigencia.regimen(), vigencia.desde(), vigencia.hasta(), tasa.igv(), tasa.ipm(), tasa.total());
    }

    // Más de dos decimales se rechazan: la base los redondearía sin avisar.
    public record DatosTasa(
            LocalDate hasta,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal igv,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal ipm) {
    }

    public record TasaVista(
            RegimenIgv regimen,
            LocalDate desde,
            LocalDate hasta,
            BigDecimal igv,
            BigDecimal ipm,
            BigDecimal total) {
    }
}
