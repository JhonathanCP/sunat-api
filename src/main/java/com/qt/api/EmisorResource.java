package com.qt.api;

import com.qt.application.AdministrarEmisores;
import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.CredencialSol;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.emisor.Direccion;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.RegimenAsignado;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.RegimenIgv;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.security.auth.x500.X500Principal;

/** Alta y configuración de los emisores. Las respuestas nunca devuelven claves ni el certificado. */
@Path("/v1/emisores")
@Produces(MediaType.APPLICATION_JSON)
public class EmisorResource {

    private static final String ESTABLECIMIENTO_PRINCIPAL = "0000";

    /** Sin estos nombres, el titular mostraría en hexadecimal los atributos donde suele ir el RUC. */
    private static final Map<String, String> ATRIBUTOS = Map.of("2.5.4.5", "SERIALNUMBER", "2.5.4.97", "ORGANIZATIONIDENTIFIER");

    private final AdministrarEmisores emisores;

    public EmisorResource(AdministrarEmisores emisores) {
        this.emisores = emisores;
    }

    @GET
    public List<EmisorVista> listar() {
        return emisores.listar().stream().map(EmisorResource::vista).toList();
    }

    @PUT
    @Path("/{ruc}")
    @Consumes(MediaType.APPLICATION_JSON)
    public EmisorVista guardar(@PathParam("ruc") String ruc, @NotNull @Valid DatosEmisor datos) {
        DatosDireccion direccion = datos.direccion();
        String establecimiento = direccion.codigoEstablecimiento() == null
                ? ESTABLECIMIENTO_PRINCIPAL : direccion.codigoEstablecimiento();
        List<RegimenAsignado> regimenes = datos.regimenIgv() == null ? List.of() : List.of(dominio(datos.regimenIgv()));
        return vista(emisores.guardar(new Emisor(new Ruc(ruc), datos.razonSocial(), datos.nombreComercial(),
                new Direccion(direccion.ubigeo(), direccion.departamento(), direccion.provincia(), direccion.distrito(),
                        direccion.detalle(), establecimiento),
                regimenes)));
    }

    @GET
    @Path("/{ruc}")
    public Response buscar(@PathParam("ruc") String ruc) {
        return emisores.buscar(new Ruc(ruc))
                .map(emisor -> Response.ok(vista(emisor)).build())
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND)
                        .entity(new ErrorApi("EMISOR_NO_REGISTRADO", "El RUC " + ruc + " no está registrado"))
                        .build());
    }

    @PUT
    @Path("/{ruc}/regimen-igv")
    @Consumes(MediaType.APPLICATION_JSON)
    public void asignarRegimen(@PathParam("ruc") String ruc, @NotNull @Valid DatosRegimen datos) {
        emisores.asignarRegimen(new Ruc(ruc), dominio(datos));
    }

    @GET
    @Path("/{ruc}/series")
    public List<SerieVista> series(@PathParam("ruc") String ruc) {
        return emisores.series(new Ruc(ruc)).stream().map(EmisorResource::vista).toList();
    }

    @POST
    @Path("/{ruc}/series")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response crearSerie(@PathParam("ruc") String ruc, @NotNull @Valid NuevaSerie datos) {
        int ultimoNumero = datos.ultimoNumero() == null ? 0 : datos.ultimoNumero();
        SerieRegistrada serie = new SerieRegistrada(new Ruc(ruc), TipoComprobante.deCodigo(datos.tipo()), datos.serie(), ultimoNumero);
        emisores.crearSerie(serie);
        return Response.status(Response.Status.CREATED).entity(vista(serie)).build();
    }

    @PUT
    @Path("/{ruc}/certificado")
    @Consumes(MediaType.APPLICATION_JSON)
    public CertificadoVista guardarCertificado(@PathParam("ruc") String ruc, @NotNull @Valid NuevoCertificado datos) {
        Ruc emisor = new Ruc(ruc);
        CertificadoDigital certificado = emisores.guardarCertificado(emisor, decodificar(datos.archivoBase64()), datos.clave());
        String titular = certificado.certificado().getSubjectX500Principal().getName(X500Principal.RFC2253, ATRIBUTOS);
        return new CertificadoVista(titular, certificado.vence(), titular.contains(emisor.valor()));
    }

    @PUT
    @Path("/{ruc}/credencial-sol")
    @Consumes(MediaType.APPLICATION_JSON)
    public void guardarSol(@PathParam("ruc") String ruc, @NotNull @Valid NuevaCredencialSol datos) {
        emisores.guardarSol(new Ruc(ruc), new CredencialSol(datos.usuario(), datos.clave()));
    }

    private static byte[] decodificar(String base64) {
        try {
            // Se quitan los saltos de línea que agregan herramientas como "base64".
            return Base64.getDecoder().decode(base64.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErrorApi("BASE64_INVALIDO", "El archivo del certificado no está en Base64"))
                    .build());
        }
    }

    private static RegimenAsignado dominio(DatosRegimen datos) {
        return new RegimenAsignado(datos.regimen(), datos.desde());
    }

    private static EmisorVista vista(Emisor emisor) {
        Direccion direccion = emisor.direccion();
        return new EmisorVista(emisor.ruc().valor(), emisor.razonSocial(), emisor.nombreComercial(),
                new DatosDireccion(direccion.ubigeo(), direccion.departamento(), direccion.provincia(), direccion.distrito(),
                        direccion.detalle(), direccion.codigoEstablecimiento()),
                emisor.regimenes().stream().map(regimen -> new DatosRegimen(regimen.regimen(), regimen.desde())).toList());
    }

    private static SerieVista vista(SerieRegistrada serie) {
        return new SerieVista(serie.tipo().codigo(), serie.serie(), serie.ultimoNumero());
    }

    public record DatosEmisor(
            @NotBlank @Size(max = 1500) String razonSocial,
            @Size(max = 1500) String nombreComercial,
            @NotNull @Valid DatosDireccion direccion,
            @Valid DatosRegimen regimenIgv) {
    }

    public record DatosDireccion(
            @NotNull String ubigeo,
            @NotBlank @Size(max = 30) String departamento,
            @NotBlank @Size(max = 30) String provincia,
            @NotBlank @Size(max = 30) String distrito,
            @NotBlank @Size(max = 200) String detalle,
            String codigoEstablecimiento) {
    }

    public record DatosRegimen(@NotNull RegimenIgv regimen, @NotNull LocalDate desde) {
    }

    public record EmisorVista(
            String ruc,
            String razonSocial,
            String nombreComercial,
            DatosDireccion direccion,
            List<DatosRegimen> regimenes) {
    }

    public record NuevaSerie(@NotNull String tipo, @NotNull String serie, Integer ultimoNumero) {
    }

    public record SerieVista(String tipo, String serie, int ultimoNumero) {
    }

    public record NuevoCertificado(@NotBlank String archivoBase64, @NotNull String clave) {
    }

    public record CertificadoVista(String titular, Instant vence, boolean contieneRuc) {
    }

    public record NuevaCredencialSol(@NotBlank @Size(max = 20) String usuario, @NotBlank String clave) {
    }
}
