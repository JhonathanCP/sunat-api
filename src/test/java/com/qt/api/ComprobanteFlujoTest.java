package com.qt.api;

import static com.qt.api.ApiDePrueba.RUC;
import static com.qt.api.ApiDePrueba.api;
import static com.qt.api.ApiDePrueba.boleta;
import static com.qt.api.ApiDePrueba.emitir;
import static com.qt.api.ApiDePrueba.factura;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ComprobanteFlujoTest {

    @BeforeEach
    void preparar() {
        ApiDePrueba.prepararEmisor();
        ApiDePrueba.prepararSerie("03", "B001");
        ApiDePrueba.prepararSerie("01", "F001");
    }

    @Test
    void emiteConNumeracionConsecutivaYSinDuplicarLosReintentos() {
        String clave = UUID.randomUUID().toString();
        String id = emitir(clave, boleta("B001", "23.60"))
                .statusCode(201)
                .body("numero", equalTo("B001-1"))
                .body("estado", equalTo("PENDIENTE_ENVIO"))
                .body("cliente.nombre", equalTo("CLIENTES VARIOS"))
                .body("totales.total", equalTo(23.6f))
                .body("hash", notNullValue())
                .body("qr", notNullValue())
                .extract().path("id");

        emitir(clave, boleta("B001", "23.60")).statusCode(201).body("id", equalTo(id)).body("numero", equalTo("B001-1"));
        emitir(clave, boleta("B001", "30.00")).statusCode(409).body("codigo", equalTo("CLAVE_REUTILIZADA"));
        emitir(UUID.randomUUID().toString(), boleta("B001", "10.00")).statusCode(201).body("numero", equalTo("B001-2"));
        emitir(UUID.randomUUID().toString(), factura("F001", "118.00")).statusCode(201).body("numero", equalTo("F001-1"));

        api().when().get("/v1/comprobantes/" + id + "/xml")
                .then()
                .statusCode(200)
                .contentType(containsString("application/xml"))
                .header("Content-Disposition", containsString(RUC + "-03-B001-1.xml"));
        api().when().get("/v1/comprobantes/" + id + "/cdr").then().statusCode(404);
        api().when().post("/v1/comprobantes/" + id + "/reenvio").then().statusCode(409).body("codigo", equalTo("NO_REENVIABLE"));
    }

    @Test
    void exigeLaClaveDeLaApi() {
        given().when().get("/v1/emisores").then().statusCode(401).body("codigo", equalTo("NO_AUTORIZADO"));
        given().header("X-API-Key", "otra").when().get("/v1/emisores").then().statusCode(401);
        // Con parámetros de matriz en el prefijo tampoco se entra; según cómo enrute, será 401 o 404.
        given().when().get("/v1;x=1/emisores").then().statusCode(anyOf(is(401), is(404)));
    }

    @Test
    void rechazaUnaSerieNoRegistrada() {
        emitir(UUID.randomUUID().toString(), boleta("B999", "10.00"))
                .statusCode(422)
                .body("codigo", equalTo("SERIE_NO_REGISTRADA"));
    }

    @Test
    void respondeSolicitudInvalidaYNoErrorInterno() {
        api().contentType(ContentType.JSON).body(boleta("B001", "10.00"))
                .when().post("/v1/comprobantes")
                .then().statusCode(400);
        api().when().get("/v1/comprobantes/no-es-un-id").then().statusCode(400);
        api().contentType(ContentType.JSON).body(Map.of("igv", 10, "ipm", 2))
                .when().put("/v1/tasas-igv/OTRO/2030-01-01")
                .then().statusCode(400);
    }

    @Test
    void noAdmiteVigenciasCruzadas() {
        api().contentType(ContentType.JSON).body(Map.of("igv", 10, "ipm", 2))
                .when().put("/v1/tasas-igv/MYPE_RESTAURANTES_HOTELES/2027-06-01")
                .then().statusCode(409).body("codigo", equalTo("VIGENCIA_CRUZADA"));
    }
}
