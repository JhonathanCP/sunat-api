package com.qt.infrastructure.sunat;

import com.qt.application.puerto.CanalSunat;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.SunatNoDisponibleException;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.emisor.Ruc;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.xml.sax.SAXException;

/** Cliente SOAP del servicio de envío de SUNAT. */
@ApplicationScoped
public class ClienteSunat implements CanalSunat {

    private static final Duration ESPERA_CONEXION = Duration.ofSeconds(15);
    /** Usuario y clave de pruebas que SUNAT publica para beta. */
    private static final String PRUEBAS = "MODDATOS";
    private static final int MENSAJE_MAXIMO = 300;
    /** Fallos del lado de SUNAT: el mismo envío puede funcionar más tarde. */
    private static final Set<String> FALLOS_DE_SUNAT = Set.of(
            "0100", "0109", "0130", "0131", "0132", "0133", "0134", "0135", "0136", "0137", "0138",
            "0140", "0200", "0201", "0250", "0251", "0253", "0254");

    private final AmbienteSunat ambiente;
    private final URI urlEnvio;
    private final Optional<URI> urlConsulta;
    private final Duration esperaRespuesta;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(ESPERA_CONEXION)
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    /** Las URL opcionales sustituyen a las del ambiente, para probar contra un servidor propio. */
    public ClienteSunat(@ConfigProperty(name = "sunat.ambiente") AmbienteSunat ambiente,
            @ConfigProperty(name = "sunat.url-envio") Optional<URI> urlEnvio,
            @ConfigProperty(name = "sunat.url-consulta") Optional<URI> urlConsulta,
            @ConfigProperty(name = "sunat.espera-respuesta", defaultValue = "60s") Duration esperaRespuesta) {
        this.ambiente = ambiente;
        this.urlEnvio = urlEnvio.orElseGet(ambiente::urlEnvio);
        this.urlConsulta = urlConsulta.or(ambiente::urlConsulta);
        this.esperaRespuesta = esperaRespuesta;
    }

    @Override
    public RespuestaSunat enviar(Ruc ruc, NumeroComprobante numero, byte[] xmlFirmado, Optional<CredencialSol> credencial) {
        Optional<CredencialSol> acceso = acceso(ruc, credencial);
        if (acceso.isEmpty()) {
            return RespuestaSunat.sinConstancia("SIN_CREDENCIAL", "El RUC no tiene usuario SOL registrado");
        }
        String nombre = Comprobante.nombreArchivo(ruc, numero);
        byte[] zip = ArchivoZip.comprimir(nombre + ".xml", xmlFirmado);
        SobreSoap respuesta = llamar(urlEnvio, "urn:sendBill", SobreSoap.sendBill(acceso.get(), nombre + ".zip", zip));

        Optional<SobreSoap.Falla> falla = respuesta.falla();
        if (falla.isPresent()) {
            return noAdmitido(falla.get());
        }
        String constancia = respuesta.texto("applicationResponse")
                .orElseThrow(() -> new SunatNoDisponibleException("SUNAT respondió sin constancia"));
        return leerConstancia(constancia);
    }

    @Override
    public Optional<RespuestaSunat> consultar(Ruc ruc, NumeroComprobante numero, Optional<CredencialSol> credencial) {
        Optional<CredencialSol> acceso = acceso(ruc, credencial);
        if (urlConsulta.isEmpty() || acceso.isEmpty()) {
            return Optional.empty();
        }
        String sobre = SobreSoap.getStatusCdr(
                acceso.get(), ruc.valor(), numero.tipo().codigo(), numero.serie(), numero.correlativo());
        SobreSoap respuesta = llamar(urlConsulta.get(), "urn:getStatusCdr", sobre);

        Optional<SobreSoap.Falla> falla = respuesta.falla();
        if (falla.isPresent()) {
            // Lanza si el fallo es de SUNAT; cualquier otro significa que no hay constancia que recuperar.
            noAdmitido(falla.get());
            return Optional.empty();
        }
        return respuesta.texto("content").map(this::leerConstancia);
    }

    /** Usuario con el que se llama a SUNAT: el RUC seguido del usuario SOL. Vacío si falta en producción. */
    private Optional<CredencialSol> acceso(Ruc ruc, Optional<CredencialSol> registrada) {
        return switch (ambiente) {
            case BETA -> Optional.of(new CredencialSol(ruc.valor() + PRUEBAS, PRUEBAS));
            case PRODUCCION -> registrada.map(sol -> new CredencialSol(ruc.valor() + sol.usuario(), sol.clave()));
        };
    }

    private SobreSoap llamar(URI url, String accion, String sobre) {
        HttpRequest peticion = HttpRequest.newBuilder(url)
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", accion)
                .POST(HttpRequest.BodyPublishers.ofString(sobre, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> respuesta = transmitir(peticion);
        SobreSoap recibido;
        try {
            recibido = SobreSoap.leer(respuesta.body());
        } catch (SAXException | IOException e) {
            throw new SunatNoDisponibleException("SUNAT respondió HTTP " + respuesta.statusCode() + " sin un XML legible", e);
        }
        // Las fallas SOAP llegan con HTTP 500 y se interpretan por su código, no por el estado.
        if (respuesta.statusCode() != 200 && recibido.falla().isEmpty()) {
            throw new SunatNoDisponibleException("SUNAT respondió HTTP " + respuesta.statusCode());
        }
        return recibido;
    }

    /**
     * La espera abarca la respuesta completa. El timeout propio de HttpRequest termina al llegar las
     * cabeceras: con un cuerpo detenido, la llamada duraría más que la reserva del envío.
     */
    private HttpResponse<byte[]> transmitir(HttpRequest peticion) {
        CompletableFuture<HttpResponse<byte[]>> llamada = http.sendAsync(peticion, HttpResponse.BodyHandlers.ofByteArray());
        try {
            return llamada.get(esperaRespuesta.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            llamada.cancel(true);
            throw new SunatNoDisponibleException("SUNAT no respondió a tiempo", e);
        } catch (ExecutionException e) {
            throw new SunatNoDisponibleException("No se pudo comunicar con SUNAT", e.getCause());
        } catch (InterruptedException e) {
            llamada.cancel(true);
            Thread.currentThread().interrupt();
            throw new SunatNoDisponibleException("Se interrumpió la llamada a SUNAT", e);
        }
    }

    private RespuestaSunat noAdmitido(SobreSoap.Falla falla) {
        String mensaje = recortar(falla.mensaje());
        String codigo = falla.codigo()
                .orElseThrow(() -> new SunatNoDisponibleException(recortar("SUNAT devolvió una falla sin código: " + mensaje)));
        if (FALLOS_DE_SUNAT.contains(codigo)) {
            throw new SunatNoDisponibleException(recortar("SUNAT no está disponible (" + codigo + "): " + mensaje));
        }
        return RespuestaSunat.sinConstancia(codigo, mensaje);
    }

    private RespuestaSunat leerConstancia(String base64) {
        byte[] zip;
        try {
            zip = Base64.getMimeDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new SunatNoDisponibleException("SUNAT devolvió una constancia ilegible", e);
        }
        return LectorCdr.leer(zip);
    }

    private static String recortar(String texto) {
        return texto.length() > MENSAJE_MAXIMO ? texto.substring(0, MENSAJE_MAXIMO) : texto;
    }
}
