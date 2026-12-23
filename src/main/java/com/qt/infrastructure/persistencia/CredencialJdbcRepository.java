package com.qt.infrastructure.persistencia;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.CredencialRepository;
import com.qt.application.puerto.CredencialSol;
import com.qt.application.puerto.LectorCertificado;
import com.qt.domain.emisor.Ruc;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import javax.sql.DataSource;

/** Guarda certificados y claves cifrados. El RUC se usa como contexto: un secreto no sirve en la fila de otro. */
@ApplicationScoped
public class CredencialJdbcRepository implements CredencialRepository {

    private static final String GUARDAR_CERTIFICADO = """
            INSERT INTO credencial (ruc, certificado, clave_certificado) VALUES (?, ?, ?)
            ON CONFLICT (ruc) DO UPDATE SET certificado = EXCLUDED.certificado,
                clave_certificado = EXCLUDED.clave_certificado, actualizado_en = now()
            """;
    private static final String GUARDAR_SOL = """
            INSERT INTO credencial (ruc, usuario_sol, clave_sol) VALUES (?, ?, ?)
            ON CONFLICT (ruc) DO UPDATE SET usuario_sol = EXCLUDED.usuario_sol, clave_sol = EXCLUDED.clave_sol,
                actualizado_en = now()
            """;
    private static final String CERTIFICADO =
            "SELECT certificado, clave_certificado FROM credencial WHERE ruc = ? AND certificado IS NOT NULL";
    private static final String SOL = "SELECT usuario_sol, clave_sol FROM credencial WHERE ruc = ? AND usuario_sol IS NOT NULL";

    private final Jdbc jdbc;
    private final CifradorAes cifrador;
    private final LectorCertificado lector;

    public CredencialJdbcRepository(DataSource origen, CifradorAes cifrador, LectorCertificado lector) {
        this.jdbc = new Jdbc(origen);
        this.cifrador = cifrador;
        this.lector = lector;
    }

    @Override
    public void guardarCertificado(Ruc ruc, byte[] pkcs12, String clave) {
        jdbc.ejecutar(GUARDAR_CERTIFICADO, ruc.valor(), cifrador.cifrar(pkcs12, ruc.valor()), cifrarTexto(clave, ruc));
    }

    @Override
    public void guardarSol(Ruc ruc, CredencialSol credencial) {
        jdbc.ejecutar(GUARDAR_SOL, ruc.valor(), credencial.usuario(), cifrarTexto(credencial.clave(), ruc));
    }

    @Override
    public Optional<CertificadoDigital> certificado(Ruc ruc) {
        return jdbc.uno(CERTIFICADO, fila -> lector.abrir(
                cifrador.descifrar(fila.getBytes("certificado"), ruc.valor()),
                descifrarTexto(fila.getBytes("clave_certificado"), ruc)), ruc.valor());
    }

    @Override
    public Optional<CredencialSol> sol(Ruc ruc) {
        return jdbc.uno(SOL, fila -> new CredencialSol(
                fila.getString("usuario_sol"), descifrarTexto(fila.getBytes("clave_sol"), ruc)), ruc.valor());
    }

    private byte[] cifrarTexto(String texto, Ruc ruc) {
        return cifrador.cifrar(texto.getBytes(StandardCharsets.UTF_8), ruc.valor());
    }

    private String descifrarTexto(byte[] cifrado, Ruc ruc) {
        return new String(cifrador.descifrar(cifrado, ruc.valor()), StandardCharsets.UTF_8);
    }
}
