package com.qt.infrastructure.persistencia;

import com.qt.application.puerto.SerieRepository;
import com.qt.domain.comprobante.NumeroComprobante;
import com.qt.domain.comprobante.SerieRegistrada;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.emisor.Ruc;
import jakarta.enterprise.context.ApplicationScoped;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

@ApplicationScoped
public class SerieJdbcRepository implements SerieRepository {

    private static final String CREAR = """
            INSERT INTO serie (ruc, tipo, serie, ultimo_numero) VALUES (?, ?, ?, ?)
            ON CONFLICT DO NOTHING
            """;
    private static final String LISTAR = "SELECT ruc, tipo, serie, ultimo_numero FROM serie WHERE ruc = ? ORDER BY tipo, serie";
    private static final String BLOQUEAR = """
            SELECT ruc, tipo, serie, ultimo_numero FROM serie
            WHERE ruc = ? AND tipo = ? AND serie = ?
            FOR UPDATE
            """;
    // La condición sobre ultimo_numero impide saltar o repetir un correlativo aunque alguien no haya bloqueado.
    private static final String CONSUMIR = """
            UPDATE serie SET ultimo_numero = ?
            WHERE ruc = ? AND tipo = ? AND serie = ? AND ultimo_numero = ? - 1
            """;

    private final Jdbc jdbc;

    public SerieJdbcRepository(DataSource origen) {
        this.jdbc = new Jdbc(origen);
    }

    @Override
    public boolean crear(SerieRegistrada serie) {
        return jdbc.ejecutar(CREAR, serie.ruc().valor(), serie.tipo().codigo(), serie.serie(), serie.ultimoNumero()) == 1;
    }

    @Override
    public List<SerieRegistrada> listar(Ruc ruc) {
        return jdbc.lista(LISTAR, SerieJdbcRepository::serie, ruc.valor());
    }

    @Override
    public Optional<SerieRegistrada> bloquear(Ruc ruc, TipoComprobante tipo, String serie) {
        return jdbc.uno(BLOQUEAR, SerieJdbcRepository::serie, ruc.valor(), tipo.codigo(), serie);
    }

    @Override
    public void consumir(Ruc ruc, NumeroComprobante numero) {
        int filas = jdbc.ejecutar(CONSUMIR, numero.correlativo(), ruc.valor(), numero.tipo().codigo(), numero.serie(),
                numero.correlativo());
        if (filas != 1) {
            throw new IllegalStateException("La numeración de la serie cambió; no se consumió " + numero + " del RUC " + ruc);
        }
    }

    private static SerieRegistrada serie(ResultSet fila) throws SQLException {
        return new SerieRegistrada(new Ruc(fila.getString("ruc")), TipoComprobante.deCodigo(fila.getString("tipo")),
                fila.getString("serie"), fila.getInt("ultimo_numero"));
    }
}
