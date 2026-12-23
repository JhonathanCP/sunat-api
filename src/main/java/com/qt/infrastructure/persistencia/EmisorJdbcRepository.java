package com.qt.infrastructure.persistencia;

import com.qt.application.puerto.EmisorRepository;
import com.qt.domain.emisor.Direccion;
import com.qt.domain.emisor.Emisor;
import com.qt.domain.emisor.RegimenAsignado;
import com.qt.domain.emisor.Ruc;
import com.qt.domain.igv.RegimenIgv;
import jakarta.enterprise.context.ApplicationScoped;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.sql.DataSource;

@ApplicationScoped
public class EmisorJdbcRepository implements EmisorRepository {

    private static final String GUARDAR = """
            INSERT INTO emisor (ruc, razon_social, nombre_comercial, ubigeo, departamento, provincia, distrito,
                direccion, codigo_establecimiento)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (ruc) DO UPDATE SET razon_social = EXCLUDED.razon_social,
                nombre_comercial = EXCLUDED.nombre_comercial, ubigeo = EXCLUDED.ubigeo,
                departamento = EXCLUDED.departamento, provincia = EXCLUDED.provincia, distrito = EXCLUDED.distrito,
                direccion = EXCLUDED.direccion, codigo_establecimiento = EXCLUDED.codigo_establecimiento,
                actualizado_en = now()
            """;
    private static final String ASIGNAR_REGIMEN = """
            INSERT INTO emisor_regimen_igv (ruc, desde, regimen) VALUES (?, ?, ?)
            ON CONFLICT (ruc, desde) DO UPDATE SET regimen = EXCLUDED.regimen
            """;
    private static final String EMISORES = """
            SELECT ruc, razon_social, nombre_comercial, ubigeo, departamento, provincia, distrito, direccion,
                codigo_establecimiento
            FROM emisor
            """;
    private static final String POR_RUC = EMISORES + " WHERE ruc = ?";
    private static final String TODOS = EMISORES + " ORDER BY ruc";
    private static final String REGIMENES_POR_RUC = "SELECT ruc, desde, regimen FROM emisor_regimen_igv WHERE ruc = ? ORDER BY desde";
    private static final String REGIMENES = "SELECT ruc, desde, regimen FROM emisor_regimen_igv ORDER BY ruc, desde";

    private final Jdbc jdbc;

    public EmisorJdbcRepository(DataSource origen) {
        this.jdbc = new Jdbc(origen);
    }

    @Override
    public void guardar(Emisor emisor) {
        Direccion direccion = emisor.direccion();
        jdbc.ejecutar(GUARDAR, emisor.ruc().valor(), emisor.razonSocial(), emisor.nombreComercial(), direccion.ubigeo(),
                direccion.departamento(), direccion.provincia(), direccion.distrito(), direccion.detalle(),
                direccion.codigoEstablecimiento());
    }

    @Override
    public void asignarRegimen(Ruc ruc, RegimenAsignado regimen) {
        jdbc.ejecutar(ASIGNAR_REGIMEN, ruc.valor(), regimen.desde(), regimen.regimen().name());
    }

    @Override
    public Optional<Emisor> buscar(Ruc ruc) {
        List<RegimenAsignado> regimenes = jdbc.lista(REGIMENES_POR_RUC, EmisorJdbcRepository::regimen, ruc.valor()).stream()
                .map(Asignacion::regimen)
                .toList();
        return jdbc.uno(POR_RUC, fila -> emisor(fila, regimenes), ruc.valor());
    }

    @Override
    public List<Emisor> listar() {
        // Dos consultas en total, no una por emisor.
        Map<String, List<RegimenAsignado>> regimenes = jdbc.lista(REGIMENES, EmisorJdbcRepository::regimen).stream()
                .collect(Collectors.groupingBy(Asignacion::ruc, Collectors.mapping(Asignacion::regimen, Collectors.toList())));
        return jdbc.lista(TODOS, fila -> emisor(fila, regimenes.getOrDefault(fila.getString("ruc"), List.of())));
    }

    private static Asignacion regimen(ResultSet fila) throws SQLException {
        return new Asignacion(fila.getString("ruc"), new RegimenAsignado(
                RegimenIgv.valueOf(fila.getString("regimen")), fila.getObject("desde", LocalDate.class)));
    }

    private static Emisor emisor(ResultSet fila, List<RegimenAsignado> regimenes) throws SQLException {
        Direccion direccion = new Direccion(
                fila.getString("ubigeo"),
                fila.getString("departamento"),
                fila.getString("provincia"),
                fila.getString("distrito"),
                fila.getString("direccion"),
                fila.getString("codigo_establecimiento"));
        return new Emisor(new Ruc(fila.getString("ruc")), fila.getString("razon_social"),
                fila.getString("nombre_comercial"), direccion, regimenes);
    }

    private record Asignacion(String ruc, RegimenAsignado regimen) {
    }
}
