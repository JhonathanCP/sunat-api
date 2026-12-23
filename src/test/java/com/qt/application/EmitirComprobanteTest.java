package com.qt.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.ComprobanteRegistrado;
import com.qt.application.puerto.FirmadorXml;
import com.qt.application.puerto.XmlFirmado;
import com.qt.domain.ReglaNegocioException;
import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Afectacion;
import com.qt.domain.comprobante.Item;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.comprobante.TipoDocumento;
import com.qt.domain.emisor.Direccion;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.RegimenAsignado;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.RegimenIgv;
import com.qt.domain.igv.TasaIgv;
import com.qt.domain.igv.VigenciaTasa;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EmitirComprobanteTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final Ruc RESTAURANTE = new Ruc("20000000001");
    private static final Ruc OTRO_RUC = new Ruc("20100070970");
    /** 31/12/2026 a las 23:30 en Lima: en UTC ya es 2027. */
    private static final Instant ANTES_DE_MEDIANOCHE = Instant.parse("2027-01-01T04:30:00Z");
    private static final Instant ENERO = Instant.parse("2027-01-02T18:00:00Z");

    private final RepositoriosEnMemoria datos = new RepositoriosEnMemoria();

    @BeforeEach
    void preparar() {
        datos.tasas.add(tasa(RegimenIgv.GENERAL, "2026-01-01", null, "15", "3"));
        datos.tasas.add(tasa(RegimenIgv.MYPE_RESTAURANTES_HOTELES, "2026-01-01", "2026-12-31", "8", "2.5"));
        datos.tasas.add(tasa(RegimenIgv.MYPE_RESTAURANTES_HOTELES, "2027-01-01", "2027-12-31", "12", "3"));
        registrarEmisor(RESTAURANTE, RegimenIgv.MYPE_RESTAURANTES_HOTELES);
        registrarEmisor(OTRO_RUC, RegimenIgv.GENERAL);
    }

    @Test
    void numeraDeFormaConsecutivaDesdeUno() {
        EmitirComprobante emitir = emitirEn(ENERO);

        assertEquals("B001-1", emitir.ejecutar(boleta(RESTAURANTE, "23.00"), "pedido-1").numero().toString());
        assertEquals("B001-2", emitir.ejecutar(boleta(RESTAURANTE, "23.00"), "pedido-2").numero().toString());
    }

    @Test
    void cadaRucLlevaSuNumeracionYSuTasa() {
        EmitirComprobante emitir = emitirEn(ENERO);
        emitir.ejecutar(boleta(RESTAURANTE, "23.00"), "a");

        ComprobanteRegistrado otro = emitir.ejecutar(boleta(OTRO_RUC, "11.80"), "a");

        assertEquals("B001-1", otro.numero().toString());
        assertEquals(new BigDecimal("18"), otro.tasaIgv());
        assertEquals(new BigDecimal("1.80"), otro.totales().igv());
    }

    @Test
    void laTasaDependeDeLaFechaEnLimaYNoEnUtc() {
        assertEquals(new BigDecimal("10.5"), emitirEn(ANTES_DE_MEDIANOCHE).ejecutar(boleta(RESTAURANTE, "20"), "a").tasaIgv());
        assertEquals(new BigDecimal("15"), emitirEn(ENERO).ejecutar(boleta(RESTAURANTE, "20"), "b").tasaIgv());
    }

    @Test
    void repetirLaSolicitudNoEmiteOtroComprobante() {
        EmitirComprobante emitir = emitirEn(ENERO);
        ComprobanteRegistrado primero = emitir.ejecutar(boleta(RESTAURANTE, "23.00"), "pedido-1");
        ComprobanteRegistrado repetido = emitir.ejecutar(boleta(RESTAURANTE, "23.0"), "pedido-1");

        assertEquals(primero.id(), repetido.id());
        assertEquals(1, datos.comprobantes.size());
    }

    @Test
    void laMismaClaveConOtrosDatosSeRechaza() {
        EmitirComprobante emitir = emitirEn(ENERO);
        emitir.ejecutar(boleta(RESTAURANTE, "23.00"), "pedido-1");

        assertCodigo("CLAVE_REUTILIZADA", () -> emitir.ejecutar(boleta(RESTAURANTE, "99.00"), "pedido-1"));
    }

    @Test
    void siFallaLaFirmaNoSeConsumeElNumero() {
        FirmadorXml firmadorRoto = (xml, certificado) -> {
            throw new IllegalStateException("fallo de firma");
        };
        assertThrows(IllegalStateException.class, () -> emitir(ENERO, firmadorRoto).ejecutar(boleta(RESTAURANTE, "23.00"), "a"));

        assertTrue(datos.comprobantes.isEmpty());
        assertEquals("B001-1", emitirEn(ENERO).ejecutar(boleta(RESTAURANTE, "23.00"), "a").numero().toString());
    }

    @Test
    void laBoletaMayorAlLimiteDebeIdentificarAlCliente() {
        EmitirComprobante emitir = emitirEn(ENERO);

        assertCodigo("BOLETA_SIN_IDENTIFICAR", () -> emitir.ejecutar(boleta(RESTAURANTE, "700.01"), "a"));
        assertEquals("B001-1", emitir.ejecutar(boleta(RESTAURANTE, "700.00"), "b").numero().toString());

        Adquirente cliente = new Adquirente(TipoDocumento.DNI, "12345678", "ANA PEREZ");
        SolicitudEmision identificada = new SolicitudEmision(RESTAURANTE, TipoComprobante.BOLETA, "B001", Moneda.PEN, cliente,
                List.of(item("700.01")));
        assertEquals("B001-2", emitir.ejecutar(identificada, "c").numero().toString());
    }

    @Test
    void sinSerieOCertificadoNoSeEmite() {
        EmitirComprobante emitir = emitirEn(ENERO);
        SolicitudEmision otraSerie = new SolicitudEmision(RESTAURANTE, TipoComprobante.BOLETA, "B999", Moneda.PEN,
                Adquirente.clientesVarios(), List.of(item("10")));
        assertCodigo("SERIE_NO_REGISTRADA", () -> emitir.ejecutar(otraSerie, "a"));

        datos.certificados.remove(RESTAURANTE);
        assertCodigo("SIN_CERTIFICADO", () -> emitir.ejecutar(boleta(RESTAURANTE, "10"), "b"));
    }

    @Test
    void elQrLlevaLosDatosQueExigeSunat() {
        ComprobanteRegistrado emitido = emitirEn(ENERO).ejecutar(boleta(RESTAURANTE, "23.00"), "a");

        assertEquals("20000000001|03|B001|1|3.00|23.00|2027-01-02|-|-|HASH", emitido.contenidoQr());
    }

    private EmitirComprobante emitirEn(Instant momento) {
        return emitir(momento, (xml, certificado) -> new XmlFirmado(xml, "HASH"));
    }

    private EmitirComprobante emitir(Instant momento, FirmadorXml firmador) {
        return new EmitirComprobante(datos.emisores(), datos.tasas(), datos.series(), datos.credenciales(), datos.comprobantes(),
                (comprobante, emisor) -> new byte[] {1}, firmador, new ConfiguracionEmision(new BigDecimal("700.00")),
                Clock.fixed(momento, LIMA));
    }

    private void registrarEmisor(Ruc ruc, RegimenIgv regimen) {
        Direccion direccion = new Direccion("230101", "TACNA", "TACNA", "TACNA", "AV. DE PRUEBA 123", "0000");
        datos.emisores.put(ruc, new Emisor(ruc, "EMPRESA " + ruc, null, direccion,
                List.of(new RegimenAsignado(regimen, LocalDate.of(2026, 1, 1)))));
        datos.series().crear(new SerieRegistrada(ruc, TipoComprobante.BOLETA, "B001", 0));
        datos.certificados.put(ruc, CERTIFICADO);
    }

    private static final CertificadoDigital CERTIFICADO = new CertificadoDigital(null, new CertificadoFalso());

    private static SolicitudEmision boleta(Ruc ruc, String precio) {
        return new SolicitudEmision(ruc, TipoComprobante.BOLETA, "B001", Moneda.PEN, Adquirente.clientesVarios(), List.of(item(precio)));
    }

    private static Item item(String precio) {
        return new Item(null, "Menú del día", "NIU", BigDecimal.ONE, new BigDecimal(precio), Afectacion.GRAVADO);
    }

    private static VigenciaTasa tasa(RegimenIgv regimen, String desde, String hasta, String igv, String ipm) {
        return new VigenciaTasa(regimen, LocalDate.parse(desde), hasta == null ? null : LocalDate.parse(hasta),
                new TasaIgv(new BigDecimal(igv), new BigDecimal(ipm)));
    }

    private static void assertCodigo(String codigo, Runnable accion) {
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class, accion::run);
        assertEquals(codigo, error.codigo());
    }
}
