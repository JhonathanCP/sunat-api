package com.qt.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;

import com.qt.infrastructure.sunat.CertificadoDePrueba;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Pasos que comparten las pruebas de la API. Todas usan la misma base de datos, así que la
 * preparación se puede repetir y cada clase numera con sus propias series.
 */
final class ApiDePrueba {

    static final String RUC = "20000000001";

    private ApiDePrueba() {
    }

    static RequestSpecification api() {
        return given().header("X-API-Key", "test-only-api-key");
    }

    static void prepararEmisor() {
        api().contentType(ContentType.JSON)
                .body(Map.of(
                        "razonSocial", "EMPRESA DE PRUEBA S.A.C.",
                        "direccion", Map.of("ubigeo", "150101", "departamento", "LIMA", "provincia", "LIMA",
                                "distrito", "LIMA", "detalle", "AV. DE PRUEBA 123"),
                        "regimenIgv", Map.of("regimen", "MYPE_RESTAURANTES_HOTELES", "desde", "2026-01-01")))
                .when().put("/v1/emisores/" + RUC)
                .then().statusCode(200);
        // Los datos iniciales terminan en 2027: sin esta vigencia las pruebas dejarían de pasar en 2028.
        api().contentType(ContentType.JSON)
                .body(Map.of("igv", 15.00, "ipm", 3.00))
                .when().put("/v1/tasas-igv/MYPE_RESTAURANTES_HOTELES/2028-01-01")
                .then().statusCode(200);
        api().contentType(ContentType.JSON)
                .body(Map.of(
                        "archivoBase64", Base64.getEncoder().encodeToString(CertificadoDePrueba.pkcs12()),
                        "clave", CertificadoDePrueba.CLAVE))
                .when().put("/v1/emisores/" + RUC + "/certificado")
                .then().statusCode(200).body("contieneRuc", is(true));
    }

    static void prepararSerie(String tipo, String serie) {
        // 409: ya la creó una prueba anterior de la misma clase.
        api().contentType(ContentType.JSON)
                .body(Map.of("tipo", tipo, "serie", serie))
                .when().post("/v1/emisores/" + RUC + "/series")
                .then().statusCode(anyOf(is(201), is(409)));
    }

    static Map<String, Object> boleta(String serie, String precio) {
        return Map.of("ruc", RUC, "tipo", "03", "serie", serie, "items", items(precio));
    }

    static Map<String, Object> factura(String serie, String precio) {
        return Map.of("ruc", RUC, "tipo", "01", "serie", serie,
                "cliente", Map.of("tipoDocumento", "6", "numeroDocumento", RUC, "nombre", "CLIENTE DE PRUEBA S.A.C."),
                "items", items(precio));
    }

    static ValidatableResponse emitir(String claveIdempotencia, Map<String, Object> pedido) {
        return api().contentType(ContentType.JSON)
                .header("Idempotency-Key", claveIdempotencia)
                .body(pedido)
                .when().post("/v1/comprobantes")
                .then();
    }

    private static List<Map<String, Object>> items(String precio) {
        return List.of(Map.of("descripcion", "Menú del día", "cantidad", 1, "precioUnitario", new BigDecimal(precio)));
    }
}
