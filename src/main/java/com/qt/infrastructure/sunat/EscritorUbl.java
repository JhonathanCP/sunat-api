package com.qt.infrastructure.sunat;

import java.math.BigDecimal;
import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.XMLSignature;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Crea los elementos de un Invoice UBL. Cada llamada agrega al final, así que el orden de llamada es el del XML. */
final class EscritorUbl {

    private static final String INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";

    private final Document documento = DocumentosXml.nuevo();
    private final Element raiz;
    private final String moneda;

    EscritorUbl(String moneda) {
        this.moneda = moneda;
        raiz = documento.createElementNS(INVOICE, "Invoice");
        documento.appendChild(raiz);
        declarar("xmlns", INVOICE);
        declarar("xmlns:cac", DocumentosXml.CAC);
        declarar("xmlns:cbc", DocumentosXml.CBC);
        declarar("xmlns:ext", DocumentosXml.EXT);
        declarar("xmlns:ds", XMLSignature.XMLNS);
    }

    Element raiz() {
        return raiz;
    }

    Element ext(Element padre, String nombre) {
        return agregar(padre, DocumentosXml.EXT, "ext:" + nombre);
    }

    Element cac(Element padre, String nombre) {
        return agregar(padre, DocumentosXml.CAC, "cac:" + nombre);
    }

    Element cbc(Element padre, String nombre, String valor) {
        Element elemento = agregar(padre, DocumentosXml.CBC, "cbc:" + nombre);
        elemento.setTextContent(valor);
        return elemento;
    }

    /** Importe en la moneda del comprobante. */
    void importe(Element padre, String nombre, BigDecimal valor) {
        cbc(padre, nombre, valor.toPlainString()).setAttribute("currencyID", moneda);
    }

    byte[] serializar() {
        return DocumentosXml.serializar(documento);
    }

    private Element agregar(Element padre, String espacio, String nombre) {
        Element elemento = documento.createElementNS(espacio, nombre);
        padre.appendChild(elemento);
        return elemento;
    }

    private void declarar(String atributo, String espacio) {
        raiz.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, atributo, espacio);
    }
}
