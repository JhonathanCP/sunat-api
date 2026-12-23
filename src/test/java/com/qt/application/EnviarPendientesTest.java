package com.qt.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.qt.application.puerto.CanalSunat;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.SunatNoDisponibleException;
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
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.TasaIgv;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class EnviarPendientesTest {

    private static final Instant AHORA = Instant.parse("2027-01-02T18:00:00Z");
    private static final RespuestaSunat ACEPTADA = new RespuestaSunat("0", "Aceptada", List.of(), new byte[] {1});

    private final RepositoriosEnMemoria datos = new RepositoriosEnMemoria();

    @Test
    void enviaTodoLoPendiente() {
        RepositoriosEnMemoria.Fila uno = pendiente(1);
        RepositoriosEnMemoria.Fila dos = pendiente(2);

        assertEquals(2, enviar(canal(() -> ACEPTADA, Optional.empty())).ejecutar(10));
        assertEquals(EstadoComprobante.ACEPTADO, uno.estado);
        assertEquals(EstadoComprobante.ACEPTADO, dos.estado);
    }

    @Test
    void respetaElTamanoDelLote() {
        pendiente(1);
        pendiente(2);

        assertEquals(1, enviar(canal(() -> ACEPTADA, Optional.empty())).ejecutar(1));
    }

    @Test
    void siSunatNoRespondeSigueSiendoPendienteYSeReintenta() {
        RepositoriosEnMemoria.Fila fila = pendiente(1);

        enviar(canal(() -> {
            throw new SunatNoDisponibleException("sin respuesta");
        }, Optional.empty())).ejecutar(10);

        assertEquals(EstadoComprobante.PENDIENTE_ENVIO, fila.estado);
        assertEquals(AHORA.plusSeconds(30), fila.proximoIntento);
        assertEquals("sin respuesta", fila.motivo);
        assertNull(fila.respuesta);
    }

    @Test
    void siSunatYaLoTeniaSeRecuperaSuConstancia() {
        // La respuesta del primer envío se perdió: SUNAT contesta 1033 y hay que consultar, no rechazar.
        RepositoriosEnMemoria.Fila fila = pendiente(1);
        RespuestaSunat yaInformado = RespuestaSunat.sinConstancia("1033", "Registrado previamente");

        enviar(canal(() -> yaInformado, Optional.of(ACEPTADA))).ejecutar(10);

        assertEquals(EstadoComprobante.ACEPTADO, fila.estado);
    }

    @Test
    void siNoSePuedeRecuperarQuedaComoErrorDeEnvio() {
        RepositoriosEnMemoria.Fila fila = pendiente(1);

        enviar(canal(() -> RespuestaSunat.sinConstancia("1033", "Registrado previamente"), Optional.empty())).ejecutar(10);

        assertEquals(EstadoComprobante.ERROR_ENVIO, fila.estado);
    }

    @Test
    void laEsperaCreceHastaUnaHora() {
        assertEquals(Duration.ofSeconds(30), EnviarPendientes.espera(1));
        assertEquals(Duration.ofMinutes(1), EnviarPendientes.espera(2));
        assertEquals(Duration.ofMinutes(4), EnviarPendientes.espera(4));
        assertEquals(Duration.ofHours(1), EnviarPendientes.espera(8));
        assertEquals(Duration.ofHours(1), EnviarPendientes.espera(500));
    }

    private EnviarPendientes enviar(CanalSunat canal) {
        return new EnviarPendientes(datos.comprobantes(), datos.credenciales(), canal, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private RepositoriosEnMemoria.Fila pendiente(int correlativo) {
        Item item = new Item(null, "Menú", "NIU", BigDecimal.ONE, new BigDecimal("23"), Afectacion.GRAVADO);
        Comprobante comprobante = Comprobante.emitir(new Ruc("20000000001"),
                new NumeroComprobante(TipoComprobante.BOLETA, "B001", correlativo), LocalDateTime.of(2027, 1, 2, 13, 0), Moneda.PEN,
                Adquirente.clientesVarios(), new TasaIgv(new BigDecimal("12"), new BigDecimal("3")), List.of(item));
        datos.comprobantes().registrar(comprobante, new XmlFirmado(new byte[] {1}, "HASH"), "clave-" + correlativo, "huella");
        return datos.comprobantes.get(comprobante.id());
    }

    private static CanalSunat canal(Supplier<RespuestaSunat> envio, Optional<RespuestaSunat> consulta) {
        return new CanalSunat() {
            @Override
            public RespuestaSunat enviar(Ruc ruc, NumeroComprobante numero, byte[] xml, Optional<CredencialSol> credencial) {
                return envio.get();
            }

            @Override
            public Optional<RespuestaSunat> consultar(Ruc ruc, NumeroComprobante numero, Optional<CredencialSol> credencial) {
                return consulta;
            }
        };
    }
}
