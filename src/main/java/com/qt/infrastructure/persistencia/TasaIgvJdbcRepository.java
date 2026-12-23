package com.qt.infrastructure.persistencia;

import com.qt.application.puerto.TasaIgvRepository;
import com.qt.domain.igv.RegimenIgv;
import com.qt.domain.igv.TablaTasasIgv;
import com.qt.domain.igv.TasaIgv;
import com.qt.domain.igv.VigenciaTasa;
import jakarta.enterprise.context.ApplicationScoped;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import javax.sql.DataSource;

@ApplicationScoped
public class TasaIgvJdbcRepository implements TasaIgvRepository {

    private static final String TODAS = "SELECT regimen, desde, hasta, igv, ipm FROM tasa_igv ORDER BY regimen, desde";
    private static final String GUARDAR = """
            INSERT INTO tasa_igv (regimen, desde, hasta, igv, ipm) VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (regimen, desde) DO UPDATE SET hasta = EXCLUDED.hasta, igv = EXCLUDED.igv, ipm = EXCLUDED.ipm
            """;

    private final Jdbc jdbc;

    public TasaIgvJdbcRepository(DataSource origen) {
        this.jdbc = new Jdbc(origen);
    }

    @Override
    public TablaTasasIgv cargar() {
        return new TablaTasasIgv(jdbc.lista(TODAS, TasaIgvJdbcRepository::vigencia));
    }

    @Override
    public void guardar(VigenciaTasa vigencia) {
        jdbc.ejecutar(GUARDAR, vigencia.regimen().name(), vigencia.desde(), vigencia.hasta(), vigencia.tasa().igv(),
                vigencia.tasa().ipm());
    }

    private static VigenciaTasa vigencia(ResultSet fila) throws SQLException {
        return new VigenciaTasa(
                RegimenIgv.valueOf(fila.getString("regimen")),
                fila.getObject("desde", LocalDate.class),
                fila.getObject("hasta", LocalDate.class),
                new TasaIgv(fila.getBigDecimal("igv"), fila.getBigDecimal("ipm")));
    }
}
