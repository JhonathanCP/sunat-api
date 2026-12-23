package com.qt.api;

import static com.qt.api.ApiDePrueba.RUC;
import static com.qt.api.ApiDePrueba.api;
import static com.qt.api.ApiDePrueba.boleta;
import static com.qt.api.ApiDePrueba.emitir;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import com.qt.application.EnviarPendientes;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class EnvioTest {

    /** Suficiente para incluir lo que hayan dejado pendiente las otras pruebas. */
    private static final int TODOS = 1000;

    @Inject
    EnviarPendientes enviarPendientes;

    @Inject
    CanalSunatFalso sunat;

    @Inject
    DataSource origen;

    @BeforeEach
    void preparar() {
        ApiDePrueba.prepararEmisor();
        ApiDePrueba.prepararSerie("03", "B002");
    }

    @AfterEach
    void restablecer() {
        sunat.simularCaida(false);
    }

    @Test
    void registraLaAceptacionYGuardaLaConstancia() {
        String id = emitirBoleta();

        enviarPendientes.ejecutar(TODOS);

        api().when().get("/v1/comprobantes/" + id)
                .then()
                .body("estado", equalTo("ACEPTADO"))
                .body("sunat.codigo", equalTo("0"))
                .body("intentos", equalTo(1));
        byte[] constancia = api().when().get("/v1/comprobantes/" + id + "/cdr")
                .then()
                .statusCode(200)
                .header("Content-Disposition", containsString("R-" + RUC + "-03-B002-"))
                .extract().asByteArray();
        assertArrayEquals(CanalSunatFalso.CONSTANCIA, constancia);
    }

    @Test
    void reintentaCuandoSunatNoResponde() throws SQLException {
        String id = emitirBoleta();
        sunat.simularCaida(true);

        enviarPendientes.ejecutar(TODOS);

        api().when().get("/v1/comprobantes/" + id)
                .then()
                .body("estado", equalTo("PENDIENTE_ENVIO"))
                .body("sunat.descripcion", equalTo("SUNAT no responde (simulado)"))
                .body("intentos", equalTo(1));

        sunat.simularCaida(false);
        adelantarProximoIntento(id);
        enviarPendientes.ejecutar(TODOS);

        api().when().get("/v1/comprobantes/" + id)
                .then()
                .body("estado", equalTo("ACEPTADO"))
                .body("intentos", equalTo(2));
    }

    private static String emitirBoleta() {
        return emitir(UUID.randomUUID().toString(), boleta("B002", "15.00")).statusCode(201).extract().path("id");
    }

    /** En lugar de esperar los 30 segundos del primer reintento. */
    private void adelantarProximoIntento(String id) throws SQLException {
        try (Connection conexion = origen.getConnection();
                PreparedStatement sentencia = conexion.prepareStatement(
                        "UPDATE comprobante SET proximo_intento = now() - interval '1 second' WHERE id = ?")) {
            sentencia.setObject(1, UUID.fromString(id));
            sentencia.executeUpdate();
        }
    }
}
