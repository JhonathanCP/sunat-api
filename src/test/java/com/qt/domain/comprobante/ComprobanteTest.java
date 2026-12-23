package com.qt.domain.comprobante;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qt.domain.ReglaNegocioException;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.TasaIgv;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ComprobanteTest {

    private static final Ruc RUC = new Ruc("20000000001");
    private static final LocalDateTime EMISION = LocalDateTime.of(2027, 1, 2, 13, 30);
    private static final TasaIgv QUINCE = new TasaIgv(new BigDecimal("12"), new BigDecimal("3"));
    private static final TasaIgv DIEZ_Y_MEDIO = new TasaIgv(new BigDecimal("8"), new BigDecimal("2.5"));

    @Test
    void separaElIgvDelPrecioQuePagaElCliente() {
        Totales totales = boleta(QUINCE, item("23.00", "2", Afectacion.GRAVADO)).totales();

        assertEquals(new BigDecimal("40.00"), totales.gravado());
        assertEquals(new BigDecimal("6.00"), totales.igv());
        assertEquals(new BigDecimal("46.00"), totales.total());
    }

    @Test
    void elTotalSiempreCoincideConLoCobrado() {
        // 3 x 9.90 al 10.5 %: la base no es exacta y el céntimo de diferencia va al IGV, no al total.
        Totales totales = boleta(DIEZ_Y_MEDIO, item("9.90", "3", Afectacion.GRAVADO)).totales();

        assertEquals(new BigDecimal("29.70"), totales.total());
        assertEquals(new BigDecimal("26.88"), totales.gravado());
        assertEquals(new BigDecimal("2.82"), totales.igv());
    }

    @Test
    void separaLoExoneradoYLoInafecto() {
        Totales totales = boleta(QUINCE,
                item("11.50", "1", Afectacion.GRAVADO),
                item("7.00", "1", Afectacion.EXONERADO),
                item("3.50", "1", Afectacion.INAFECTO)).totales();

        assertEquals(new BigDecimal("10.00"), totales.gravado());
        assertEquals(new BigDecimal("7.00"), totales.exonerado());
        assertEquals(new BigDecimal("3.50"), totales.inafecto());
        assertEquals(new BigDecimal("1.50"), totales.igv());
        assertEquals(new BigDecimal("22.00"), totales.total());
        assertEquals(new BigDecimal("20.50"), totales.valorVenta());
    }

    @Test
    void losImportesRespetanLasToleranciasDeSunat() {
        // Reglas 3103, 3271 y 3291: SUNAT recalcula con la tasa y admite una diferencia de 1.
        for (TasaIgv tasa : List.of(QUINCE, DIEZ_Y_MEDIO)) {
            List<Item> items = IntStream.rangeClosed(1, 60)
                    .mapToObj(i -> item(String.valueOf(i * 1.25), String.valueOf(i % 5 + 1), Afectacion.GRAVADO))
                    .toList();
            Comprobante comprobante = emitir(numero(TipoComprobante.BOLETA, "B001"), Adquirente.clientesVarios(), tasa, items);

            comprobante.lineas().forEach(linea -> {
                BigDecimal igvRecalculado = linea.valorVenta().multiply(tasa.total()).movePointLeft(2);
                assertCercano(igvRecalculado, linea.igv());
                assertCercano(linea.valorUnitario().multiply(linea.item().cantidad()), linea.valorVenta());
            });
            assertCercano(comprobante.totales().gravado().multiply(tasa.total()).movePointLeft(2), comprobante.totales().igv());
        }
    }

    @Test
    void laFacturaExigeClienteConRuc() {
        Adquirente conDni = new Adquirente(TipoDocumento.DNI, "12345678", "ANA PEREZ");
        ReglaNegocioException error = assertThrows(ReglaNegocioException.class, () -> emitir(
                numero(TipoComprobante.FACTURA, "F001"), conDni, QUINCE, List.of(item("10", "1", Afectacion.GRAVADO))));
        assertEquals("FACTURA_SIN_RUC", error.codigo());
    }

    @Test
    void elNombreDelArchivoSigueElFormatoDeSunat() {
        assertEquals("20000000001-03-B001-1", boleta(QUINCE, item("10", "1", Afectacion.GRAVADO)).nombreArchivo());
    }

    @Test
    void rechazaDatosQueSunatRechazaria() {
        assertThrows(ReglaNegocioException.class, () -> numero(TipoComprobante.FACTURA, "B001"));
        assertThrows(ReglaNegocioException.class, () -> numero(TipoComprobante.BOLETA, "B01"));
        assertThrows(ReglaNegocioException.class, () -> new NumeroComprobante(TipoComprobante.BOLETA, "B001", 100_000_000));
        assertThrows(ReglaNegocioException.class, () -> new Adquirente(TipoDocumento.DNI, "1234", "ANA PEREZ"));
        assertThrows(ReglaNegocioException.class, () -> new Adquirente(TipoDocumento.RUC, "20100070971", "EMPRESA"));
        assertThrows(ReglaNegocioException.class, () -> item("0", "1", Afectacion.GRAVADO));
        assertThrows(ReglaNegocioException.class, () -> item("10", "-1", Afectacion.GRAVADO));
        assertThrows(ReglaNegocioException.class, () -> boleta(QUINCE, item("0.001", "1", Afectacion.GRAVADO)));
        assertThrows(ReglaNegocioException.class, () -> emitir(
                numero(TipoComprobante.BOLETA, "B001"), Adquirente.clientesVarios(), QUINCE, List.of()));
    }

    @Test
    void limpiaLosTextosQueRomperianElXml() {
        Item item = new Item(" ", "Lomo\r\nsaltado\u0007  especial ", "NIU", BigDecimal.ONE, BigDecimal.TEN, Afectacion.GRAVADO);

        assertEquals("Lomo saltado especial", item.descripcion());
        assertNull(item.codigo());
        assertEquals("ANA PEREZ", new Adquirente(TipoDocumento.DNI, "12345678", " ANA\tPEREZ ").nombre());
    }

    @Test
    void laSerieNuevaEmpiezaEnUno() {
        assertEquals("B001-1", new SerieRegistrada(RUC, TipoComprobante.BOLETA, "B001", 0).siguiente().toString());
        assertEquals("F001-251", new SerieRegistrada(RUC, TipoComprobante.FACTURA, "F001", 250).siguiente().toString());
    }

    @Test
    void clasificaLaRespuestaDeSunatPorRango() {
        assertEquals(EstadoComprobante.ACEPTADO, RespuestaSunat.sinConstancia("0", "Aceptada").estado());
        assertEquals(EstadoComprobante.ACEPTADO_CON_OBSERVACIONES,
                new RespuestaSunat("0", "Aceptada", List.of("4439 - No está en el padrón"), null).estado());
        assertEquals(EstadoComprobante.RECHAZADO, RespuestaSunat.sinConstancia("3462", "Tasa distinta").estado());
        assertEquals(EstadoComprobante.ERROR_ENVIO, RespuestaSunat.sinConstancia("0102", "Clave incorrecta").estado());
        assertEquals(EstadoComprobante.ERROR_ENVIO, RespuestaSunat.sinConstancia("SIN_CREDENCIAL", "Falta usuario SOL").estado());
    }

    private static void assertCercano(BigDecimal esperado, BigDecimal real) {
        BigDecimal diferencia = esperado.subtract(real).abs().setScale(4, RoundingMode.HALF_UP);
        assertTrue(diferencia.compareTo(new BigDecimal("0.5")) < 0, "Diferencia de " + diferencia);
    }

    private static Comprobante boleta(TasaIgv tasa, Item... items) {
        return emitir(numero(TipoComprobante.BOLETA, "B001"), Adquirente.clientesVarios(), tasa, List.of(items));
    }

    private static Comprobante emitir(NumeroComprobante numero, Adquirente adquirente, TasaIgv tasa, List<Item> items) {
        return Comprobante.emitir(RUC, numero, EMISION, Moneda.PEN, adquirente, tasa, items);
    }

    private static NumeroComprobante numero(TipoComprobante tipo, String serie) {
        return new NumeroComprobante(tipo, serie, 1);
    }

    private static Item item(String precio, String cantidad, Afectacion afectacion) {
        return new Item(null, "Plato de prueba", "NIU", new BigDecimal(cantidad), new BigDecimal(precio), afectacion);
    }
}
