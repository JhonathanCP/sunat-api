# sunat-api

Microservicio de facturación electrónica: numera, calcula, firma y envía comprobantes **directo a SUNAT**, sin intermediarios (SEE - Del Contribuyente). Admite varios RUC.

Quarkus 3.40 LTS, Java 21 y PostgreSQL, con la misma estructura de los servicios de QuantumTechPE.

## Qué hace hoy

| Función | Estado |
|---|---|
| Factura y boleta al contado (gravado, exonerado, inafecto) | Listo |
| Varios RUC, cada uno con su certificado, series y régimen de IGV | Listo |
| Tasas de IGV configurables, con fecha de vigencia | Listo |
| Numeración consecutiva, sin repetidos ni saltos | Listo |
| Envío en segundo plano con reintentos | Listo |
| PDF, notas de crédito y débito, resumen diario, bajas, guía de remisión | Pendiente |
| Venta al crédito, descuentos, propina o recargo al consumo, bolsas (ICBPER), detracción | Pendiente |

## Cómo funciona

```
caja ──POST /v1/comprobantes──▶ numera, calcula IGV, firma y guarda ──▶ responde al instante
                                              │
                          tarea cada 10 s ────┴──▶ SUNAT ──▶ guarda la constancia (CDR)
```

La caja no espera a SUNAT. Si SUNAT está caída, el comprobante queda `PENDIENTE_ENVIO` y se reintenta solo.

| Estado | Significa |
|---|---|
| `PENDIENTE_ENVIO` | Emitido y firmado; se puede entregar. Falta la respuesta de SUNAT |
| `ACEPTADO` | Válido |
| `ACEPTADO_CON_OBSERVACIONES` | Válido, pero revisa las observaciones |
| `RECHAZADO` | Sin validez. Hay que corregir y emitir otro; el número no se reutiliza |
| `ERROR_ENVIO` | SUNAT no admitió el envío (por ejemplo, clave SOL incorrecta). Corrige y usa `/reenvio` |

## Probarlo en tu máquina

Necesitas Java 21 y Docker (Quarkus levanta PostgreSQL solo).

```bash
./mvnw quarkus:dev      # http://localhost:8080/api/sunat   ·   Swagger: /q/swagger-ui
./mvnw verify           # estilo, arquitectura y pruebas
```

En Windows usa `.\mvnw.cmd` en lugar de `./mvnw`. Los ejemplos con `curl` y `keytool` son para Git Bash.

Para beta sirve cualquier certificado. Crea uno de prueba **fuera del repositorio**:

```bash
keytool -genkeypair -alias prueba -keyalg RSA -keysize 2048 -sigalg SHA256withRSA -validity 365 \
  -dname "CN=PRUEBA SAC, OU=20000000001, O=PRUEBA SAC, C=PE" \
  -storetype PKCS12 -keystore ~/prueba.p12 -storepass prueba123
```

Configura un emisor y emite una boleta:

```bash
API=http://localhost:8080/api/sunat/v1; H='-H Content-Type:application/json -H X-API-Key:dev-only-api-key'

curl -X PUT $API/emisores/20000000001 $H -d '{
  "razonSocial": "RESTAURANTE DE PRUEBA S.A.C.",
  "direccion": {"ubigeo": "230101", "departamento": "TACNA", "provincia": "TACNA", "distrito": "TACNA", "detalle": "AV. DE PRUEBA 123"},
  "regimenIgv": {"regimen": "MYPE_RESTAURANTES_HOTELES", "desde": "2026-01-01"}}'

curl -X PUT $API/emisores/20000000001/certificado $H \
  -d "{\"archivoBase64\": \"$(base64 -w0 ~/prueba.p12)\", \"clave\": \"prueba123\"}"

curl -X POST $API/emisores/20000000001/series $H -d '{"tipo": "03", "serie": "B001"}'

curl -X POST $API/comprobantes $H -H 'Idempotency-Key: pedido-1' -d '{
  "ruc": "20000000001", "tipo": "03", "serie": "B001",
  "items": [{"descripcion": "Menú del día", "cantidad": 2, "precioUnitario": 23.00}]}'
```

El precio unitario **incluye IGV**. La tasa y el número no se envían: los resuelve el servicio.

`Idempotency-Key` identifica el pedido. Si la caja reintenta con la misma clave, recibe el mismo comprobante y no se emite otro.

## Probar contra SUNAT

En GitHub: *Actions → Prueba contra SUNAT beta → Run workflow*. Envía una factura y una boleta ficticias y muestra la respuesta. En tu máquina:

```bash
./mvnw test -Dtest=SunatBetaTest -Dsunat.beta=true                      # Linux, macOS o Git Bash
.\mvnw.cmd test "-Dtest=SunatBetaTest" "-Dsunat.beta=true"              # PowerShell
```

Esta prueba no necesita Docker. Busca en la salida las líneas `SUNAT BETA`.

Beta solo valida la estructura del XML. No revisa si la tasa de IGV te corresponde ni si tu certificado está registrado.

## Tasas de IGV

Vienen cargadas las de 2026 y 2027. **Confírmalas con el contador antes de producción.**

```bash
curl $API/tasas-igv $H
# Si el Congreso prorroga la tasa reducida, se corrige sin desplegar nada:
curl -X PUT $API/tasas-igv/MYPE_RESTAURANTES_HOTELES/2027-01-01 $H -d '{"hasta": "2027-12-31", "igv": 8, "ipm": 3}'
```

El régimen se asigna por RUC y fecha con `PUT /emisores/{ruc}/regimen-igv`. Los comprobantes ya emitidos no cambian.

## Configuración

| Variable | Para qué |
|---|---|
| `SUNAT_AMBIENTE` | `BETA` (por defecto) o `PRODUCCION`. Producción emite comprobantes con efecto tributario |
| `SUNAT_API_KEY` | Clave que deben enviar los clientes en `X-API-Key`. Obligatoria |
| `SUNAT_CLAVE_CIFRADO` | 32 bytes en Base64 (`openssl rand -base64 32`). Cifra certificados y claves SOL. Si se pierde, hay que volver a cargarlos |
| `QUARKUS_DATASOURCE_JDBC_URL`, `_USERNAME`, `_PASSWORD` | PostgreSQL. Usa una base distinta por ambiente: la numeración de beta no debe mezclarse con la real |

## Antes de pasar a producción

- [ ] Certificado digital de cada RUC, registrado en SOL con la opción *SEE - Del Contribuyente*
- [ ] Usuario SOL **secundario** con perfil de envío de documentos electrónicos
- [ ] Régimen y tasas de IGV confirmados con el contador
- [ ] Copia de seguridad diaria de la base fuera del servidor (contiene los XML y las constancias)
- [ ] Contrastar con las reglas de validación vigentes de SUNAT

## Estructura

```
src/main/java/com/qt/
  api/              recursos REST y DTO
  application/      casos de uso y puertos
  domain/           comprobantes, emisores e IGV, sin framework
  infrastructure/   SUNAT (XML, firma, SOAP), PostgreSQL y configuración
```

`ArquitecturaTest` comprueba en cada compilación que el dominio no dependa de lo demás.
