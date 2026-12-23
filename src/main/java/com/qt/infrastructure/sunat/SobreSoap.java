package com.qt.infrastructure.sunat;

import com.qt.application.puerto.CredencialSol;
import java.io.IOException;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/** Sobres SOAP 1.1 del servicio de SUNAT: arma las peticiones y lee las respuestas. */
final class SobreSoap {

    /** Falla SOAP. El código puede faltar si la falla no viene de las validaciones de SUNAT. */
    record Falla(Optional<String> codigo, String mensaje) {
    }

    private static final Pattern CUATRO_DIGITOS = Pattern.compile("(?<!\\d)\\d{4}(?!\\d)");
    private static final String PLANTILLA = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\""
            + " xmlns:ser=\"http://service.sunat.gob.pe\""
            + " xmlns:wsse=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd\">"
            + "<soapenv:Header><wsse:Security><wsse:UsernameToken>"
            + "<wsse:Username>%s</wsse:Username><wsse:Password>%s</wsse:Password>"
            + "</wsse:UsernameToken></wsse:Security></soapenv:Header>"
            + "<soapenv:Body>%s</soapenv:Body></soapenv:Envelope>";

    private final Document documento;

    private SobreSoap(Document documento) {
        this.documento = documento;
    }

    static String sendBill(CredencialSol acceso, String nombreZip, byte[] zip) {
        return sobre(acceso, "<ser:sendBill><fileName>" + escapar(nombreZip) + "</fileName><contentFile>"
                + Base64.getEncoder().encodeToString(zip) + "</contentFile></ser:sendBill>");
    }

    static String getStatusCdr(CredencialSol acceso, String ruc, String tipo, String serie, int numero) {
        return sobre(acceso, "<ser:getStatusCdr><rucComprobante>" + escapar(ruc) + "</rucComprobante><tipoComprobante>"
                + escapar(tipo) + "</tipoComprobante><serieComprobante>" + escapar(serie) + "</serieComprobante><numeroComprobante>"
                + numero + "</numeroComprobante></ser:getStatusCdr>");
    }

    static SobreSoap leer(byte[] cuerpo) throws SAXException, IOException {
        return new SobreSoap(DocumentosXml.parsear(cuerpo));
    }

    /** Texto del primer elemento con ese nombre local, si existe y no está vacío. */
    Optional<String> texto(String nombre) {
        return Optional.ofNullable(documento.getElementsByTagNameNS("*", nombre).item(0))
                .map(nodo -> nodo.getTextContent().strip())
                .filter(valor -> !valor.isEmpty());
    }

    Optional<Falla> falla() {
        if (documento.getElementsByTagNameNS("*", "Fault").getLength() == 0) {
            return Optional.empty();
        }
        String codigoSoap = texto("faultcode").orElse("");
        String motivo = texto("faultstring").orElse("");
        Optional<String> codigo = ultimoCodigo(codigoSoap).or(() -> Optional.of(motivo).filter(SobreSoap::esCodigo));
        String mensaje = detalle()
                .filter(detalle -> !detalle.equals(motivo))
                .map(detalle -> motivo.isEmpty() ? detalle : motivo + " - " + detalle)
                .orElse(motivo);
        return Optional.of(new Falla(codigo, mensaje));
    }

    /** Texto de detail/message. */
    private Optional<String> detalle() {
        Node detalle = documento.getElementsByTagNameNS("*", "detail").item(0);
        if (detalle == null) {
            return Optional.empty();
        }
        for (Node hijo = detalle.getFirstChild(); hijo != null; hijo = hijo.getNextSibling()) {
            if ("message".equals(hijo.getLocalName())) {
                return Optional.of(hijo.getTextContent().strip()).filter(valor -> !valor.isEmpty());
            }
        }
        return Optional.empty();
    }

    /** El motivo cuenta como código solo si no trae nada más: un año suelto en un mensaje no es un rechazo. */
    private static boolean esCodigo(String motivo) {
        return motivo.matches("\\d{4}");
    }

    /** SUNAT manda el código como "soap-env:Client.0306" o "ns0:1033". */
    private static Optional<String> ultimoCodigo(String texto) {
        Matcher grupos = CUATRO_DIGITOS.matcher(texto);
        String ultimo = null;
        while (grupos.find()) {
            ultimo = grupos.group();
        }
        return Optional.ofNullable(ultimo);
    }

    private static String sobre(CredencialSol acceso, String operacion) {
        return PLANTILLA.formatted(escapar(acceso.usuario()), escapar(acceso.clave()), operacion);
    }

    private static String escapar(String valor) {
        return valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }
}
