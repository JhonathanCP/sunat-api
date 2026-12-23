package com.qt.api;

import com.qt.application.ConsultarComprobantes;
import com.qt.application.EmitirComprobante;
import com.qt.application.SolicitudEmision;
import com.qt.application.puerto.ComprobanteRegistrado;
import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Afectacion;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.Item;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.comprobante.TipoDocumento;
import com.qt.domain.comprobante.Totales;
import com.qt.domain.emisor.Ruc;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Emisión y consulta de facturas y boletas. */
@Path("/v1/comprobantes")
@Produces(MediaType.APPLICATION_JSON)
public class ComprobanteResource {

    private static final String UNIDAD_POR_DEFECTO = "NIU";
    private static final String TIPO_ZIP = "application/zip";

    private final EmitirComprobante emitirComprobante;
    private final ConsultarComprobantes consultas;

    public ComprobanteResource(EmitirComprobante emitirComprobante, ConsultarComprobantes consultas) {
        this.emitirComprobante = emitirComprobante;
        this.consultas = consultas;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response emitir(@HeaderParam("Idempotency-Key") @NotBlank @Size(max = 100) String claveIdempotencia,
            @NotNull @Valid Pedido pedido) {
        ComprobanteRegistrado registrado = emitirComprobante.ejecutar(dominio(pedido), claveIdempotencia);
        return Response.status(Response.Status.CREATED).entity(vista(registrado)).build();
    }

    @GET
    @Path("/{id}")
    public ComprobanteVista buscar(@PathParam("id") String id) {
        return vista(exigir(id));
    }

    @GET
    @Path("/{id}/xml")
    @Produces(MediaType.APPLICATION_XML)
    public Response xml(@PathParam("id") String id) {
        ComprobanteRegistrado registrado = exigir(id);
        byte[] xml = consultas.xmlFirmado(registrado.id()).orElseThrow(NotFoundException::new);
        return adjunto(xml, MediaType.APPLICATION_XML, nombreArchivo(registrado) + ".xml");
    }

    @GET
    @Path("/{id}/cdr")
    @Produces(TIPO_ZIP)
    public Response cdr(@PathParam("id") String id) {
        ComprobanteRegistrado registrado = exigir(id);
        byte[] constancia = consultas.constancia(registrado.id()).orElseThrow(NotFoundException::new);
        return adjunto(constancia, TIPO_ZIP, "R-" + nombreArchivo(registrado) + ".zip");
    }

    @POST
    @Path("/{id}/reenvio")
    public Response reenviar(@PathParam("id") String id) {
        consultas.reenviar(exigir(id).id());
        return Response.accepted().build();
    }

    private ComprobanteRegistrado exigir(String id) {
        return consultas.buscar(Parametros.leer(id, UUID::fromString)).orElseThrow(NotFoundException::new);
    }

    private static String nombreArchivo(ComprobanteRegistrado registrado) {
        return Comprobante.nombreArchivo(registrado.ruc(), registrado.numero());
    }

    private static Response adjunto(byte[] contenido, String tipo, String nombre) {
        return Response.ok(contenido, tipo)
                .header("Content-Disposition", "attachment; filename=\"" + nombre + "\"")
                .build();
    }

    private static SolicitudEmision dominio(Pedido pedido) {
        Moneda moneda = pedido.moneda() == null ? Moneda.PEN : pedido.moneda();
        DatosCliente cliente = pedido.cliente();
        Adquirente adquirente = cliente == null
                ? Adquirente.clientesVarios()
                : new Adquirente(TipoDocumento.deCodigo(cliente.tipoDocumento()), cliente.numeroDocumento(), cliente.nombre());
        List<Item> items = pedido.items().stream().map(ComprobanteResource::dominio).toList();
        return new SolicitudEmision(new Ruc(pedido.ruc()), TipoComprobante.deCodigo(pedido.tipo()), pedido.serie(), moneda,
                adquirente, items);
    }

    private static Item dominio(DatosItem item) {
        return new Item(item.codigo(), item.descripcion(),
                item.unidadMedida() == null ? UNIDAD_POR_DEFECTO : item.unidadMedida(),
                item.cantidad(), item.precioUnitario(),
                item.afectacion() == null ? Afectacion.GRAVADO : item.afectacion());
    }

    private static ComprobanteVista vista(ComprobanteRegistrado registrado) {
        Adquirente adquirente = registrado.adquirente();
        Totales totales = registrado.totales();
        return new ComprobanteVista(
                registrado.id(),
                registrado.ruc().valor(),
                registrado.numero().tipo().codigo(),
                registrado.numero().toString(),
                registrado.emision(),
                registrado.moneda(),
                new DatosCliente(adquirente.tipoDocumento().codigo(), adquirente.numeroDocumento(), adquirente.nombre()),
                registrado.tasaIgv(),
                new TotalesVista(totales.gravado(), totales.exonerado(), totales.inafecto(), totales.igv(), totales.total()),
                registrado.hashFirma(),
                registrado.contenidoQr(),
                registrado.estado(),
                new SunatVista(registrado.codigoSunat(), registrado.descripcionSunat(), registrado.observacionesSunat()),
                registrado.intentos());
    }

    public record Pedido(
            @NotNull String ruc,
            @NotNull String tipo,
            @NotNull String serie,
            Moneda moneda,
            @Valid DatosCliente cliente,
            @NotNull List<@NotNull @Valid DatosItem> items) {
    }

    public record DatosCliente(@NotNull String tipoDocumento, @NotNull String numeroDocumento, String nombre) {
    }

    public record DatosItem(
            String codigo,
            @NotNull String descripcion,
            String unidadMedida,
            @NotNull BigDecimal cantidad,
            @NotNull BigDecimal precioUnitario,
            Afectacion afectacion) {
    }

    public record ComprobanteVista(
            UUID id,
            String ruc,
            String tipo,
            String numero,
            LocalDateTime emision,
            Moneda moneda,
            DatosCliente cliente,
            BigDecimal tasaIgv,
            TotalesVista totales,
            String hash,
            String qr,
            EstadoComprobante estado,
            SunatVista sunat,
            int intentos) {
    }

    public record TotalesVista(BigDecimal gravado, BigDecimal exonerado, BigDecimal inafecto, BigDecimal igv, BigDecimal total) {
    }

    public record SunatVista(String codigo, String descripcion, List<String> observaciones) {
    }
}
