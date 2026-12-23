package com.qt.infrastructure.sunat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.SunatNoDisponibleException;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.comprobante.TipoComprobante;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

class ClienteSunatTest {

    private static final NumeroComprobante NUMERO = new NumeroComprobante(TipoComprobante.FACTURA, "F001", 7);
    private static final byte[] XML = "<Invoice>Peña &amp; hijos</Invoice>".getBytes(StandardCharsets.UTF_8);
    private static final Optional<CredencialSol> SOL = Optional.of(new CredencialSol("EMISOR01", "s<e&cr\"eta'"));

    private static final Duration ESPERA = Duration.ofSeconds(5);

    private record Peticion(String accion, String tipoContenido, byte[] cuerpo) {
    }

    private final List<Peticion> peticiones = new ArrayList<>();
    private HttpServer servidor;
    private URI url;
    private int estado = 200;
    private String respuesta = "";

    @BeforeEach
    void levantarSunatFalsa() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            peticiones.add(new Peticion(intercambio.getRequestHeaders().getFirst("SOAPAction"),
                    intercambio.getRequestHeaders().getFirst("Content-Type"), intercambio.getRequestBody().readAllBytes()));
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.sendResponseHeaders(estado, cuerpo.length == 0 ? -1 : cuerpo.length);
            try (OutputStream salida = intercambio.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        servidor.start();
        url = URI.create("http://" + servidor.getAddress().getHostString() + ":" + servidor.getAddress().getPort() + "/billService");
    }

    @AfterEach
    void apagarSunatFalsa() {
        servidor.stop(0);
    }

    @Test
    void devuelveAceptadoConLaConstancia() {
        byte[] cdr = cdr("0", "La Factura numero F001-7, ha sido aceptada");
        respuesta = aceptacion(cdr);

        RespuestaSunat resultado = beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals("0", resultado.codigo());
        assertEquals("La Factura numero F001-7, ha sido aceptada", resultado.descripcion());
        assertEquals(EstadoComprobante.ACEPTADO, resultado.estado());
        assertArrayEquals(cdr, resultado.constancia());
    }

    @Test
    void recogeLasObservacionesDeLaConstancia() {
        respuesta = aceptacion(cdr("0", "Aceptada", "4252 - Primera observación", "4287 - Segunda"));

        RespuestaSunat resultado = beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals(List.of("4252 - Primera observación", "4287 - Segunda"), resultado.observaciones());
        assertEquals(EstadoComprobante.ACEPTADO_CON_OBSERVACIONES, resultado.estado());
    }

    @Test
    void devuelveRechazadoSiLaConstanciaTraeUnCodigoDeRechazo() {
        respuesta = aceptacion(cdr("2800", "El dato ingresado en el tipo de documento del receptor no esta permitido"));

        RespuestaSunat resultado = beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals("2800", resultado.codigo());
        assertEquals(EstadoComprobante.RECHAZADO, resultado.estado());
    }

    @Test
    void unaFallaDeValidacionSeDevuelveSinConstancia() {
        estado = 500;
        respuesta = falla("soap-env:Client.0306", "No se puede leer el archivo XML", "Detalle: línea 1");

        RespuestaSunat resultado = beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals("0306", resultado.codigo());
        assertEquals("No se puede leer el archivo XML - Detalle: línea 1", resultado.descripcion());
        assertEquals(EstadoComprobante.ERROR_ENVIO, resultado.estado());
        assertEquals(null, resultado.constancia());
    }

    @Test
    void reconoceElCodigoDeUnComprobanteYaInformado() {
        estado = 500;
        respuesta = falla("ns0:1033", "El comprobante fue registrado previamente", "El comprobante fue registrado previamente");

        RespuestaSunat resultado = beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals("1033", resultado.codigo());
        assertEquals("El comprobante fue registrado previamente", resultado.descripcion());
    }

    @Test
    void tomaElCodigoDelMotivoSiElFaultcodeNoLoTrae() {
        estado = 500;
        respuesta = falla("soap-env:Client", "0151", null);

        assertEquals("0151", beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty()).codigo());
    }

    @Test
    void unFalloInternoDeSunatPermiteReintentar() {
        estado = 500;
        respuesta = falla("soap-env:Server.0109", "El sistema no puede responder su solicitud", null);

        SunatNoDisponibleException error = enviarEnBetaEsperandoFallo();

        assertTrue(error.getMessage().contains("0109"), error.getMessage());
    }

    @Test
    void unaFallaSinCodigoPermiteReintentarConUnMensajeRecortado() {
        estado = 500;
        respuesta = falla("soap-env:Server", "x".repeat(1000), null);

        assertEquals(300, enviarEnBetaEsperandoFallo().getMessage().length());
    }

    @Test
    void unHttp503PermiteReintentar() {
        estado = 503;
        respuesta = "<html><body>Service Unavailable</body></html>";

        assertTrue(enviarEnBetaEsperandoFallo().getMessage().contains("503"));
    }

    @Test
    void unHttpDeErrorSinFallaSoapPermiteReintentar() {
        estado = 500;
        respuesta = aceptacion(cdr("0", "Aceptada"));

        assertEquals("SUNAT respondió HTTP 500", enviarEnBetaEsperandoFallo().getMessage());
    }

    @Test
    void unaRespuestaQueNoEsXmlPermiteReintentar() {
        respuesta = "mantenimiento";

        assertTrue(enviarEnBetaEsperandoFallo().getMessage().contains("XML"));
    }

    @Test
    void unaRespuestaSinConstanciaPermiteReintentar() {
        respuesta = sobre("<br:sendBillResponse xmlns:br=\"http://service.sunat.gob.pe\"><applicationResponse/></br:sendBillResponse>");

        enviarEnBetaEsperandoFallo();
    }

    @Test
    void unaConstanciaIlegiblePermiteReintentar() {
        respuesta = aceptacion("esto no es un zip".getBytes(StandardCharsets.UTF_8));

        assertEquals("SUNAT devolvió una constancia ilegible", enviarEnBetaEsperandoFallo().getMessage());
    }

    @Test
    void unaConstanciaDescomunalNoSeDescomprimeEntera() {
        byte[] bomba = ArchivoZip.comprimir("R-enorme.xml", new byte[ArchivoZip.DESCOMPRIMIDO_MAXIMO + 1]);
        respuesta = aceptacion(bomba);

        assertEquals("SUNAT devolvió una constancia ilegible", enviarEnBetaEsperandoFallo().getMessage());
    }

    @Test
    void unaConexionRechazadaPermiteReintentar() {
        servidor.stop(0);

        assertEquals("No se pudo comunicar con SUNAT", enviarEnBetaEsperandoFallo().getMessage());
    }

    @Test
    void enBetaUsaElUsuarioDePruebasAunqueHayaCredencial() throws Exception {
        respuesta = aceptacion(cdr("0", "Aceptada"));

        beta().enviar(DatosDePrueba.RUC, NUMERO, XML, SOL);

        assertEquals("20000000001MODDATOS", texto(recibido(), "Username"));
        assertEquals("MODDATOS", texto(recibido(), "Password"));
        assertEquals("urn:sendBill", peticiones.get(0).accion());
        assertEquals("text/xml; charset=utf-8", peticiones.get(0).tipoContenido());
    }

    @Test
    void enProduccionUsaElRucSeguidoDelUsuarioSol() throws Exception {
        respuesta = aceptacion(cdr("0", "Aceptada"));

        produccion().enviar(DatosDePrueba.RUC, NUMERO, XML, SOL);

        assertEquals("20000000001EMISOR01", texto(recibido(), "Username"));
        assertEquals("s<e&cr\"eta'", texto(recibido(), "Password"));
    }

    @Test
    void enProduccionSinCredencialNoLlamaASunat() {
        RespuestaSunat resultado = produccion().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals("SIN_CREDENCIAL", resultado.codigo());
        assertEquals(EstadoComprobante.ERROR_ENVIO, resultado.estado());
        assertEquals(0, peticiones.size());
    }

    @Test
    void elZipEnviadoContieneExactamenteElXmlFirmado() throws Exception {
        respuesta = aceptacion(cdr("0", "Aceptada"));

        beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty());

        assertEquals("20000000001-01-F001-7.zip", texto(recibido(), "fileName"));
        byte[] zip = Base64.getDecoder().decode(texto(recibido(), "contentFile"));
        try (ZipInputStream entradas = new ZipInputStream(new ByteArrayInputStream(zip))) {
            assertEquals("20000000001-01-F001-7.xml", entradas.getNextEntry().getName());
            assertArrayEquals(XML, entradas.readAllBytes());
            assertEquals(null, entradas.getNextEntry());
        }
    }

    @Test
    void laConsultaRecuperaLaConstancia() throws Exception {
        byte[] cdr = cdr("0", "Aceptada");
        respuesta = estadoCdr("<content>" + Base64.getEncoder().encodeToString(cdr) + "</content>"
                + "<statusCode>0004</statusCode><statusMessage>La constancia existe</statusMessage>");

        Optional<RespuestaSunat> resultado = produccion().consultar(DatosDePrueba.RUC, NUMERO, SOL);

        assertEquals("0", resultado.orElseThrow().codigo());
        assertArrayEquals(cdr, resultado.orElseThrow().constancia());
        assertEquals("urn:getStatusCdr", peticiones.get(0).accion());
        assertEquals("20000000001", texto(recibido(), "rucComprobante"));
        assertEquals("01", texto(recibido(), "tipoComprobante"));
        assertEquals("F001", texto(recibido(), "serieComprobante"));
        assertEquals("7", texto(recibido(), "numeroComprobante"));
    }

    @Test
    void laConsultaSinContenidoNoDevuelveNada() {
        respuesta = estadoCdr("<statusCode>0011</statusCode><statusMessage>El comprobante no existe</statusMessage>");

        assertFalse(produccion().consultar(DatosDePrueba.RUC, NUMERO, SOL).isPresent());
        assertEquals(1, peticiones.size());
    }

    @Test
    void unaFallaEnLaConsultaSeClasificaComoEnElEnvio() {
        estado = 500;
        respuesta = falla("soap-env:Client.0010", "No se encontró el comprobante", null);
        assertFalse(produccion().consultar(DatosDePrueba.RUC, NUMERO, SOL).isPresent());

        respuesta = falla("soap-env:Server.0200", "No se pudo procesar", null);
        assertThrows(SunatNoDisponibleException.class, () -> produccion().consultar(DatosDePrueba.RUC, NUMERO, SOL));
    }

    @Test
    void unNumeroSueltoEnElMotivoNoEsUnRechazo() {
        // Sin código en faultcode, "2026" no puede leerse como un rechazo: el comprobante debe reintentarse.
        estado = 500;
        respuesta = falla("soap-env:Server", "Mantenimiento programado hasta el 31 de diciembre de 2026", null);

        enviarEnBetaEsperandoFallo();
    }

    @Test
    void noEsperaSinLimiteUnaRespuestaAMedias() {
        servidor.createContext("/lento", intercambio -> {
            intercambio.sendResponseHeaders(200, 1000);
            intercambio.getResponseBody().write('<');
            intercambio.getResponseBody().flush();
        });
        ClienteSunat cliente = new ClienteSunat(AmbienteSunat.BETA, Optional.of(url.resolve("/lento")), Optional.empty(),
                Duration.ofMillis(300));

        long inicio = System.nanoTime();
        assertThrows(SunatNoDisponibleException.class, () -> cliente.enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty()));
        assertTrue(Duration.ofNanos(System.nanoTime() - inicio).toSeconds() < 5);
    }

    @Test
    void noConsultaEnBetaNiSinCredencial() {
        ClienteSunat sinConsulta = new ClienteSunat(AmbienteSunat.BETA, Optional.of(url), Optional.empty(), ESPERA);

        assertFalse(sinConsulta.consultar(DatosDePrueba.RUC, NUMERO, SOL).isPresent());
        assertFalse(produccion().consultar(DatosDePrueba.RUC, NUMERO, Optional.empty()).isPresent());
        assertEquals(0, peticiones.size());
    }

    @Test
    void cadaAmbienteDeSunatTieneSusDirecciones() {
        assertEquals("e-beta.sunat.gob.pe", AmbienteSunat.BETA.urlEnvio().getHost());
        assertFalse(AmbienteSunat.BETA.urlConsulta().isPresent());
        assertEquals("e-factura.sunat.gob.pe", AmbienteSunat.PRODUCCION.urlEnvio().getHost());
        assertTrue(AmbienteSunat.PRODUCCION.urlConsulta().isPresent());
    }

    private ClienteSunat beta() {
        return new ClienteSunat(AmbienteSunat.BETA, Optional.of(url), Optional.empty(), ESPERA);
    }

    private ClienteSunat produccion() {
        return new ClienteSunat(AmbienteSunat.PRODUCCION, Optional.of(url), Optional.of(url), ESPERA);
    }

    private SunatNoDisponibleException enviarEnBetaEsperandoFallo() {
        return assertThrows(SunatNoDisponibleException.class,
                () -> beta().enviar(DatosDePrueba.RUC, NUMERO, XML, Optional.empty()));
    }

    private Document recibido() throws Exception {
        return DocumentosXml.parsear(peticiones.get(0).cuerpo());
    }

    private static String texto(Document xml, String nombre) {
        return xml.getElementsByTagNameNS("*", nombre).item(0).getTextContent();
    }

    private static String sobre(String cuerpo) {
        return "<soap-env:Envelope xmlns:soap-env=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap-env:Body>"
                + cuerpo + "</soap-env:Body></soap-env:Envelope>";
    }

    private static String aceptacion(byte[] zipCdr) {
        return sobre("<br:sendBillResponse xmlns:br=\"http://service.sunat.gob.pe\"><applicationResponse>"
                + Base64.getEncoder().encodeToString(zipCdr) + "</applicationResponse></br:sendBillResponse>");
    }

    private static String estadoCdr(String contenido) {
        return sobre("<br:getStatusCdrResponse xmlns:br=\"http://service.sunat.gob.pe\"><statusCdr>" + contenido
                + "</statusCdr></br:getStatusCdrResponse>");
    }

    private static String falla(String codigo, String motivo, String detalle) {
        return sobre("<soap-env:Fault><faultcode>" + codigo + "</faultcode><faultstring>" + motivo + "</faultstring>"
                + (detalle == null ? "" : "<detail><message>" + detalle + "</message></detail>") + "</soap-env:Fault>");
    }

    /** Constancia como la de SUNAT: un ZIP con una carpeta vacía y el ApplicationResponse. */
    private static byte[] cdr(String codigo, String descripcion, String... observaciones) {
        StringBuilder notas = new StringBuilder();
        for (String observacion : observaciones) {
            notas.append("<cbc:Note>").append(observacion).append("</cbc:Note>");
        }
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<ar:ApplicationResponse xmlns:ar=\"urn:oasis:names:specification:ubl:schema:xsd:ApplicationResponse-2\""
                + " xmlns:cac=\"" + DocumentosXml.CAC + "\" xmlns:cbc=\"" + DocumentosXml.CBC + "\">" + notas
                + "<cac:DocumentResponse><cac:Response><cbc:ResponseCode>" + codigo + "</cbc:ResponseCode><cbc:Description>"
                + descripcion + "</cbc:Description></cac:Response></cac:DocumentResponse></ar:ApplicationResponse>";
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(salida)) {
            zip.putNextEntry(new ZipEntry("dummy/"));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("R-20000000001-01-F001-7.xml"));
            zip.write(xml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return salida.toByteArray();
    }
}
