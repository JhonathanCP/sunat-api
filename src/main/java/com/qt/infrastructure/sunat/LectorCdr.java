package com.qt.infrastructure.sunat;

import com.qt.application.puerto.SunatNoDisponibleException;
import com.qt.domain.comprobante.RespuestaSunat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/** Lee la constancia de recepción (CDR): un ApplicationResponse UBL dentro de un ZIP. */
final class LectorCdr {

    private static final String ILEGIBLE = "SUNAT devolvió una constancia ilegible";

    private LectorCdr() {
    }

    static RespuestaSunat leer(byte[] zipCdr) {
        try {
            Element raiz = DocumentosXml.parsear(ArchivoZip.extraerXml(zipCdr)).getDocumentElement();
            Element respuesta = unico(unico(raiz, DocumentosXml.CAC, "DocumentResponse"), DocumentosXml.CAC, "Response");
            String codigo = unico(respuesta, DocumentosXml.CBC, "ResponseCode").getTextContent().strip();
            String descripcion = hijos(respuesta, DocumentosXml.CBC, "Description").stream()
                    .map(nodo -> nodo.getTextContent().strip())
                    .findFirst()
                    .orElse("");
            List<String> observaciones = hijos(raiz, DocumentosXml.CBC, "Note").stream()
                    .map(nodo -> nodo.getTextContent().strip())
                    .toList();
            return new RespuestaSunat(codigo, descripcion, observaciones, zipCdr);
        } catch (IOException | SAXException e) {
            throw new SunatNoDisponibleException(ILEGIBLE, e);
        }
    }

    private static Element unico(Element padre, String espacio, String nombre) throws IOException {
        return hijos(padre, espacio, nombre).stream()
                .findFirst()
                .orElseThrow(() -> new IOException("A la constancia le falta " + nombre));
    }

    /** Solo hijos directos: hay elementos con el mismo nombre en otros niveles. */
    private static List<Element> hijos(Element padre, String espacio, String nombre) {
        List<Element> encontrados = new ArrayList<>();
        for (Node nodo = padre.getFirstChild(); nodo != null; nodo = nodo.getNextSibling()) {
            if (nodo instanceof Element elemento && espacio.equals(elemento.getNamespaceURI())
                    && nombre.equals(elemento.getLocalName())) {
                encontrados.add(elemento);
            }
        }
        return encontrados;
    }
}
