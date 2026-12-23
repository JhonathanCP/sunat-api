package com.qt.infrastructure.sunat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.XmlFirmado;
import com.qt.domain.comprobante.Afectacion;
import java.nio.charset.StandardCharsets;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMValidateContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class FirmadorXmlDsigTest {

    private static CertificadoDigital certificado;
    private static XmlFirmado firmado;

    @BeforeAll
    static void firmarUnaFactura() {
        certificado = CertificadoDePrueba.crear();
        byte[] xml = new GeneradorUbl().generar(
                DatosDePrueba.factura(DatosDePrueba.item("P01", "Ají de gallina & más\nporción", "1", "11.80", Afectacion.GRAVADO)),
                DatosDePrueba.emisor("La Ñusta"));
        firmado = new FirmadorXmlDsig().firmar(xml, certificado);
    }

    @Test
    void laFirmaSigueValidaAlReleerLosBytes() throws Exception {
        assertTrue(esValida(firmado.contenido()));
    }

    @Test
    void laFirmaDejaDeSerValidaSiCambiaUnImporte() throws Exception {
        String alterado = texto().replace(">11.80<", ">10.80<");

        assertFalse(alterado.equals(texto()));
        assertFalse(esValida(alterado.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void elHashEsElDigestValueDeLaFirma() throws Exception {
        Document xml = DocumentosXml.parsear(firmado.contenido());

        assertEquals(xml.getElementsByTagNameNS(XMLSignature.XMLNS, "DigestValue").item(0).getTextContent(), firmado.hash());
        assertEquals(44, firmado.hash().length());
    }

    @Test
    void laFirmaVaEnLaExtensionConLosAlgoritmosQuePideSunat() throws Exception {
        Document xml = DocumentosXml.parsear(firmado.contenido());
        Element firma = (Element) xml.getElementsByTagNameNS(XMLSignature.XMLNS, "Signature").item(0);

        assertEquals("ds:Signature", firma.getTagName());
        assertEquals("SignSUNAT", firma.getAttribute("Id"));
        assertEquals("ext:ExtensionContent", firma.getParentNode().getNodeName());
        assertTrue(texto().contains("URI=\"\""));
        assertTrue(texto().contains("http://www.w3.org/2001/04/xmldsig-more#rsa-sha256"));
        assertTrue(texto().contains("http://www.w3.org/2001/04/xmlenc#sha256"));
        assertTrue(texto().contains("http://www.w3.org/TR/2001/REC-xml-c14n-20010315"));
        assertEquals(1, xml.getElementsByTagNameNS(XMLSignature.XMLNS, "X509Certificate").getLength());
    }

    @Test
    void laFirmaNoTieneSaltosDeLineaEnElBase64() throws Exception {
        Document xml = DocumentosXml.parsear(firmado.contenido());

        assertFalse(texto().contains("\r"));
        assertFalse(texto().contains("&#13;"));
        for (String nombre : new String[] {"SignatureValue", "X509Certificate"}) {
            assertFalse(xml.getElementsByTagNameNS(XMLSignature.XMLNS, nombre).item(0).getTextContent().contains("\n"), nombre);
        }
    }

    @Test
    void rechazaUnXmlConDoctype() {
        byte[] xml = "<!DOCTYPE a [<!ENTITY b \"c\">]><a>&b;</a>".getBytes(StandardCharsets.UTF_8);

        assertThrows(IllegalStateException.class, () -> new FirmadorXmlDsig().firmar(xml, certificado));
    }

    private static String texto() {
        return new String(firmado.contenido(), StandardCharsets.UTF_8);
    }

    private static boolean esValida(byte[] xml) throws Exception {
        Document documento = DocumentosXml.parsear(xml);
        DOMValidateContext contexto = new DOMValidateContext(
                certificado.certificado().getPublicKey(),
                documento.getElementsByTagNameNS(XMLSignature.XMLNS, "Signature").item(0));
        return XMLSignatureFactory.getInstance("DOM").unmarshalXMLSignature(contexto).validate(contexto);
    }
}
