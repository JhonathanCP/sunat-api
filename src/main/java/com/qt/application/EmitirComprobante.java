package com.qt.application;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.ComprobanteRegistrado;
import com.qt.application.puerto.ComprobanteRepository;
import com.qt.application.puerto.CredencialRepository;
import com.qt.application.puerto.EmisorRepository;
import com.qt.application.puerto.FirmadorXml;
import com.qt.application.puerto.GeneradorXml;
import com.qt.application.puerto.SerieRepository;
import com.qt.application.puerto.TasaIgvRepository;
import com.qt.application.puerto.XmlFirmado;
import com.qt.domain.ReglaNegocioException;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.TasaIgv;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Numera, calcula, firma y guarda un comprobante. No llama a SUNAT: el restaurante
 * puede cobrar aunque SUNAT esté caída, y el envío lo hace {@link EnviarPendientes}.
 *
 * <p>Todo ocurre en una transacción. Si algo falla, el correlativo no se consume.
 */
@ApplicationScoped
public class EmitirComprobante {

    private final EmisorRepository emisores;
    private final TasaIgvRepository tasas;
    private final SerieRepository series;
    private final CredencialRepository credenciales;
    private final ComprobanteRepository comprobantes;
    private final GeneradorXml generador;
    private final FirmadorXml firmador;
    private final ConfiguracionEmision configuracion;
    private final Clock reloj;

    public EmitirComprobante(EmisorRepository emisores, TasaIgvRepository tasas, SerieRepository series,
            CredencialRepository credenciales, ComprobanteRepository comprobantes, GeneradorXml generador,
            FirmadorXml firmador, ConfiguracionEmision configuracion, Clock reloj) {
        this.emisores = emisores;
        this.tasas = tasas;
        this.series = series;
        this.credenciales = credenciales;
        this.comprobantes = comprobantes;
        this.generador = generador;
        this.firmador = firmador;
        this.configuracion = configuracion;
        this.reloj = reloj;
    }

    /**
     * Repetir la misma solicitud con la misma clave devuelve el comprobante ya emitido, sin
     * emitir otro: protege de los reintentos de la caja cuando se corta la red.
     */
    @Transactional
    public ComprobanteRegistrado ejecutar(SolicitudEmision solicitud, String claveIdempotencia) {
        String huella = huella(solicitud);
        // El bloqueo de la serie va primero: dos solicitudes iguales a la vez se atienden en orden.
        SerieRegistrada serie = series.bloquear(solicitud.ruc(), solicitud.tipo(), solicitud.serie())
                .orElseThrow(() -> new ReglaNegocioException("SERIE_NO_REGISTRADA",
                        "La serie " + solicitud.serie() + " no está registrada para el RUC " + solicitud.ruc()));
        Optional<ComprobanteRegistrado> previo = comprobantes.buscarPorClave(solicitud.ruc(), claveIdempotencia);
        if (previo.isPresent()) {
            return repetido(previo.get(), huella);
        }

        Emisor emisor = emisores.buscar(solicitud.ruc())
                .orElseThrow(() -> new ReglaNegocioException("EMISOR_NO_REGISTRADO",
                        "El RUC " + solicitud.ruc() + " no está registrado"));
        LocalDateTime ahora = LocalDateTime.now(reloj).truncatedTo(ChronoUnit.SECONDS);
        TasaIgv tasa = tasas.cargar().vigente(emisor.regimenEn(ahora.toLocalDate()), ahora.toLocalDate());

        Comprobante comprobante = Comprobante.emitir(solicitud.ruc(), serie.siguiente(), ahora, solicitud.moneda(),
                solicitud.adquirente(), tasa, solicitud.items());
        exigirIdentificacion(comprobante);

        XmlFirmado xml = firmador.firmar(generador.generar(comprobante, emisor), certificadoVigente(solicitud.ruc()));
        comprobantes.registrar(comprobante, xml, claveIdempotencia, huella);
        series.consumir(solicitud.ruc(), comprobante.numero());
        return comprobantes.buscar(comprobante.id())
                .orElseThrow(() -> new IllegalStateException("No se encontró el comprobante recién guardado"));
    }

    private static ComprobanteRegistrado repetido(ComprobanteRegistrado previo, String huella) {
        if (!previo.huellaSolicitud().equals(huella)) {
            throw new ReglaNegocioException("CLAVE_REUTILIZADA",
                    "La clave de idempotencia ya se usó con otros datos, en el comprobante " + previo.numero());
        }
        return previo;
    }

    /** El monto límite está en soles; en otra moneda no se evalúa. */
    private void exigirIdentificacion(Comprobante comprobante) {
        boolean superaLimite = comprobante.moneda() == Moneda.PEN
                && comprobante.totales().total().compareTo(configuracion.boletaMontoIdentificacion()) > 0;
        if (comprobante.numero().tipo() == TipoComprobante.BOLETA && superaLimite && !comprobante.adquirente().estaIdentificado()) {
            throw new ReglaNegocioException("BOLETA_SIN_IDENTIFICAR",
                    "Una boleta mayor a S/ " + configuracion.boletaMontoIdentificacion() + " debe identificar al cliente");
        }
    }

    private CertificadoDigital certificadoVigente(Ruc ruc) {
        CertificadoDigital certificado = credenciales.certificado(ruc)
                .orElseThrow(() -> new ReglaNegocioException("SIN_CERTIFICADO", "El RUC " + ruc + " no tiene certificado digital"));
        if (!certificado.vigenteEn(reloj.instant())) {
            throw new ReglaNegocioException("CERTIFICADO_VENCIDO",
                    "El certificado del RUC " + ruc + " no está vigente. Vence: " + certificado.vence());
        }
        return certificado;
    }

    private static String huella(SolicitudEmision solicitud) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(solicitud.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
