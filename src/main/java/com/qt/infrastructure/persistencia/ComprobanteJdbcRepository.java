package com.qt.infrastructure.persistencia;

import com.qt.application.puerto.ComprobanteRegistrado;
import com.qt.application.puerto.ComprobanteRepository;
import com.qt.application.puerto.EnvioPendiente;
import com.qt.application.puerto.XmlFirmado;
import com.qt.domain.ReglaNegocioException;
import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.EstadoComprobante;
import com.qt.domain.comprobante.Moneda;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.RespuestaSunat;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.comprobante.TipoDocumento;
import com.qt.domain.comprobante.Totales;
import com.qt.domain.emisor.Ruc;
import jakarta.enterprise.context.ApplicationScoped;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

@ApplicationScoped
public class ComprobanteJdbcRepository implements ComprobanteRepository {

    private static final String CLAVE_UNICA = "comprobante_ruc_clave_idempotencia_key";
    private static final String VIOLACION_DE_UNICIDAD = "23505";
    private static final int CODIGO_MAXIMO = 20;
    private static final int MOTIVO_MAXIMO = 500;

    private static final String REGISTRAR = """
            INSERT INTO comprobante (id, ruc, tipo, serie, numero, clave_idempotencia, huella_solicitud, emision, moneda,
                adquirente_tipo, adquirente_numero, adquirente_nombre, tasa_igv, total_gravado, total_exonerado,
                total_inafecto, total_igv, total, xml_firmado, hash_firma, estado, proximo_intento)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDIENTE_ENVIO', now())
            """;
    private static final String CONSULTA = """
            SELECT id, ruc, tipo, serie, numero, emision, moneda, adquirente_tipo, adquirente_numero, adquirente_nombre,
                tasa_igv, total_gravado, total_exonerado, total_inafecto, total_igv, total, hash_firma, huella_solicitud,
                estado, codigo_sunat, descripcion_sunat, observaciones_sunat, intentos
            FROM comprobante
            """;
    private static final String POR_ID = CONSULTA + " WHERE id = ?";
    private static final String POR_CLAVE = CONSULTA + " WHERE ruc = ? AND clave_idempotencia = ?";
    private static final String XML = "SELECT xml_firmado FROM comprobante WHERE id = ?";
    private static final String CONSTANCIA = "SELECT constancia FROM comprobante WHERE id = ? AND constancia IS NOT NULL";
    // SKIP LOCKED: dos instancias nunca toman la misma fila ni se esperan entre sí.
    private static final String TOMAR_PENDIENTE = """
            UPDATE comprobante SET intentos = intentos + 1, proximo_intento = ?
            WHERE id = (SELECT id FROM comprobante
                        WHERE estado = 'PENDIENTE_ENVIO' AND proximo_intento <= ?
                        ORDER BY proximo_intento
                        LIMIT 1
                        FOR UPDATE SKIP LOCKED)
            RETURNING id, ruc, tipo, serie, numero, xml_firmado, intentos
            """;
    private static final String REGISTRAR_RESPUESTA = """
            UPDATE comprobante SET estado = ?, codigo_sunat = ?, descripcion_sunat = ?, observaciones_sunat = ?,
                constancia = ?, respondido_en = ?
            WHERE id = ?
            """;
    private static final String REPROGRAMAR = "UPDATE comprobante SET proximo_intento = ?, descripcion_sunat = ? WHERE id = ?";
    private static final String REABRIR = """
            UPDATE comprobante SET estado = 'PENDIENTE_ENVIO', proximo_intento = ?, intentos = 0
            WHERE id = ? AND estado = 'ERROR_ENVIO'
            """;

    private final Jdbc jdbc;

    public ComprobanteJdbcRepository(DataSource origen) {
        this.jdbc = new Jdbc(origen);
    }

    @Override
    public void registrar(Comprobante comprobante, XmlFirmado xml, String claveIdempotencia, String huellaSolicitud) {
        NumeroComprobante numero = comprobante.numero();
        Adquirente adquirente = comprobante.adquirente();
        Totales totales = comprobante.totales();
        try {
            jdbc.ejecutar(REGISTRAR, comprobante.id(), comprobante.ruc().valor(), numero.tipo().codigo(), numero.serie(),
                    numero.correlativo(), claveIdempotencia, huellaSolicitud, comprobante.emision(), comprobante.moneda().name(),
                    adquirente.tipoDocumento().codigo(), adquirente.numeroDocumento(), adquirente.nombre(), comprobante.tasa().total(),
                    totales.gravado(), totales.exonerado(), totales.inafecto(), totales.igv(), totales.total(), xml.contenido(),
                    xml.hash());
        } catch (ErrorPersistenciaException e) {
            // La serie bloqueada ya ordena las repeticiones: solo llega aquí la misma clave usada en otra serie.
            if (esClaveRepetida((SQLException) e.getCause())) {
                throw new ReglaNegocioException("CLAVE_REUTILIZADA", "La clave de idempotencia ya se usó con otros datos");
            }
            throw e;
        }
    }

    @Override
    public Optional<ComprobanteRegistrado> buscar(UUID id) {
        return jdbc.uno(POR_ID, ComprobanteJdbcRepository::comprobante, id);
    }

    @Override
    public Optional<ComprobanteRegistrado> buscarPorClave(Ruc ruc, String claveIdempotencia) {
        return jdbc.uno(POR_CLAVE, ComprobanteJdbcRepository::comprobante, ruc.valor(), claveIdempotencia);
    }

    @Override
    public Optional<byte[]> xmlFirmado(UUID id) {
        return jdbc.uno(XML, fila -> fila.getBytes("xml_firmado"), id);
    }

    @Override
    public Optional<byte[]> constancia(UUID id) {
        return jdbc.uno(CONSTANCIA, fila -> fila.getBytes("constancia"), id);
    }

    @Override
    public Optional<EnvioPendiente> tomarPendiente(Instant ahora, Duration reserva) {
        return jdbc.uno(TOMAR_PENDIENTE, ComprobanteJdbcRepository::pendiente, utc(ahora.plus(reserva)), utc(ahora));
    }

    @Override
    public void registrarRespuesta(UUID id, EstadoComprobante estado, RespuestaSunat respuesta, Instant momento) {
        jdbc.ejecutar(REGISTRAR_RESPUESTA, estado.name(), recortar(respuesta.codigo(), CODIGO_MAXIMO), respuesta.descripcion(),
                respuesta.observaciones().toArray(String[]::new), respuesta.constancia(), utc(momento), id);
    }

    @Override
    public void reprogramar(UUID id, Instant proximoIntento, String motivo) {
        jdbc.ejecutar(REPROGRAMAR, utc(proximoIntento), recortar(motivo, MOTIVO_MAXIMO), id);
    }

    @Override
    public boolean reabrir(UUID id, Instant ahora) {
        return jdbc.ejecutar(REABRIR, utc(ahora), id) == 1;
    }

    private static boolean esClaveRepetida(SQLException error) {
        return VIOLACION_DE_UNICIDAD.equals(error.getSQLState()) && error.getMessage().contains(CLAVE_UNICA);
    }

    private static OffsetDateTime utc(Instant momento) {
        return momento.atOffset(ZoneOffset.UTC);
    }

    /** Evita que un texto largo de SUNAT haga fallar el guardado de su propia respuesta. */
    private static String recortar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    private static NumeroComprobante numero(ResultSet fila) throws SQLException {
        return new NumeroComprobante(TipoComprobante.deCodigo(fila.getString("tipo")), fila.getString("serie"), fila.getInt("numero"));
    }

    private static EnvioPendiente pendiente(ResultSet fila) throws SQLException {
        return new EnvioPendiente(fila.getObject("id", UUID.class), new Ruc(fila.getString("ruc")), numero(fila),
                fila.getBytes("xml_firmado"), fila.getInt("intentos"));
    }

    private static ComprobanteRegistrado comprobante(ResultSet fila) throws SQLException {
        Adquirente adquirente = new Adquirente(TipoDocumento.deCodigo(fila.getString("adquirente_tipo")),
                fila.getString("adquirente_numero"), fila.getString("adquirente_nombre"));
        Totales totales = new Totales(fila.getBigDecimal("total_gravado"), fila.getBigDecimal("total_exonerado"),
                fila.getBigDecimal("total_inafecto"), fila.getBigDecimal("total_igv"), fila.getBigDecimal("total"));
        return new ComprobanteRegistrado(
                fila.getObject("id", UUID.class),
                new Ruc(fila.getString("ruc")),
                numero(fila),
                fila.getObject("emision", LocalDateTime.class),
                Moneda.valueOf(fila.getString("moneda")),
                adquirente,
                fila.getBigDecimal("tasa_igv"),
                totales,
                fila.getString("hash_firma"),
                fila.getString("huella_solicitud"),
                EstadoComprobante.valueOf(fila.getString("estado")),
                fila.getString("codigo_sunat"),
                fila.getString("descripcion_sunat"),
                List.of((String[]) fila.getArray("observaciones_sunat").getArray()),
                fila.getInt("intentos"));
    }
}
