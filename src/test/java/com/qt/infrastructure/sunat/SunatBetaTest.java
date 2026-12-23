package com.qt.infrastructure.sunat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.qt.application.puerto.XmlFirmado;
import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Afectacion;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.Item;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.comprobante.TipoDocumento;
import com.qt.domain.igv.TasaIgv;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Envía comprobantes ficticios al ambiente BETA real de SUNAT. Solo corre a pedido, con
 * {@code -Dsunat.beta=true}: SUNAT bloquea la IP de quien usa beta de forma repetitiva.
 */
@EnabledIfSystemProperty(named = "sunat.beta", matches = "true")
class SunatBetaTest {

    /** La tasa general vale en cualquier fecha; la especial depende del día en que corra la prueba. */
    private static final TasaIgv GENERAL = new TasaIgv(new BigDecimal("15"), new BigDecimal("3"));
    /** Beta recuerda los números ya usados, así que cada ejecución toma uno distinto. */
    private static final int CORRELATIVO = (int) (Instant.now().getEpochSecond() % 90_000_000) + 1;

    @Test
    void sunatAceptaUnaFactura() {
        enviar(TipoComprobante.FACTURA, "F001", new Adquirente(TipoDocumento.RUC, "20100070970", "CLIENTE DE PRUEBA S.A."));
    }

    @Test
    void sunatAceptaUnaBoletaDeClientesVarios() {
        enviar(TipoComprobante.BOLETA, "B001", Adquirente.clientesVarios());
    }

    private static void enviar(TipoComprobante tipo, String serie, Adquirente adquirente) {
        List<Item> items = List.of(
                DatosDePrueba.item("P001", "Menú del día", "2", "23.60", Afectacion.GRAVADO),
                DatosDePrueba.item(null, "Fruta fresca", "1", "5.00", Afectacion.EXONERADO));
        Comprobante comprobante = Comprobante.emitir(DatosDePrueba.RUC, new NumeroComprobante(tipo, serie, CORRELATIVO),
                LocalDateTime.now(ZoneId.of("America/Lima")), Moneda.PEN, adquirente, GENERAL, items);
        XmlFirmado xml = new FirmadorXmlDsig().firmar(
                new GeneradorUbl().generar(comprobante, DatosDePrueba.emisor("LA PICANTERIA")), CertificadoDePrueba.crear());
        ClienteSunat sunat = new ClienteSunat(AmbienteSunat.BETA, Optional.empty(), Optional.empty(), Duration.ofSeconds(60));

        RespuestaSunat respuesta = sunat.enviar(comprobante.ruc(), comprobante.numero(), xml.contenido(), Optional.empty());

        System.out.println("SUNAT BETA " + comprobante.nombreArchivo() + " -> " + respuesta.codigo() + " | " + respuesta.descripcion()
                + " | observaciones: " + respuesta.observaciones());
        assertEquals(EstadoComprobante.ACEPTADO, respuesta.estado(), respuesta.descripcion());
    }
}
