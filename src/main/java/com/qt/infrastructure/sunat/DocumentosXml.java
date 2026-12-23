package com.qt.infrastructure.sunat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Lectura y escritura de XML con DOM, común a todo el paquete. */
final class DocumentosXml {

    static final String CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    static final String CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    static final String EXT = "urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2";

    private DocumentosXml() {
    }

    static Document nuevo() {
        return constructor().newDocument();
    }

    static Document parsear(byte[] xml) throws SAXException, IOException {
        return constructor().parse(new ByteArrayInputStream(xml));
    }

    /** UTF-8 y sin indentar: cualquier espacio añadido después de firmar invalida la firma. */
    static byte[] serializar(Document documento) {
        try {
            Transformer transformador = TransformerFactory.newInstance().newTransformer();
            transformador.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformador.setOutputProperty(OutputKeys.INDENT, "no");
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            transformador.transform(new DOMSource(documento), new StreamResult(salida));
            return salida.toByteArray();
        } catch (TransformerException e) {
            throw new IllegalStateException("No se pudo serializar el XML", e);
        }
    }

    private static DocumentBuilder constructor() {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            // Sin DTD no hay entidades externas ni expansión de entidades.
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder constructor = fabrica.newDocumentBuilder();
            // El manejador por defecto lanza el error sin escribirlo en la consola.
            constructor.setErrorHandler(new DefaultHandler());
            return constructor;
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("No se pudo preparar el lector de XML", e);
        }
    }
}
