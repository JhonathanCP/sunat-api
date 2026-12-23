package com.qt.infrastructure.sunat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.qt.domain.comprobante.Afectacion;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.Item;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

class GeneradorUblTest {

    private final GeneradorUbl generador = new GeneradorUbl();

    @Test
    void generaUnaFacturaGravadaConSusImportes() throws Exception {
        Document xml = generar(DatosDePrueba.factura(
                DatosDePrueba.item("P01", "Picante a la tacneña", "2", "35.50", Afectacion.GRAVADO),
                DatosDePrueba.item(null, "Chicha morada", "3", "4.00", Afectacion.GRAVADO)));

        assertEquals("F001-1", valor(xml, "/f:Invoice/cbc:ID"));
        assertEquals("2026-03-05", valor(xml, "/f:Invoice/cbc:IssueDate"));
        assertEquals("09:07:00", valor(xml, "/f:Invoice/cbc:IssueTime"));
        assertEquals("01", valor(xml, "/f:Invoice/cbc:InvoiceTypeCode"));
        assertEquals("0101", valor(xml, "/f:Invoice/cbc:InvoiceTypeCode/@listID"));
        assertEquals("12.66", valor(xml, "/f:Invoice/cac:TaxTotal/cbc:TaxAmount"));
        assertEquals("70.34", valor(xml, "/f:Invoice/cac:TaxTotal/cac:TaxSubtotal/cbc:TaxableAmount"));
        assertEquals("70.34", valor(xml, "/f:Invoice/cac:LegalMonetaryTotal/cbc:LineExtensionAmount"));
        assertEquals("83.00", valor(xml, "/f:Invoice/cac:LegalMonetaryTotal/cbc:TaxInclusiveAmount"));
        assertEquals("83.00", valor(xml, "/f:Invoice/cac:LegalMonetaryTotal/cbc:PayableAmount"));

        String primera = "/f:Invoice/cac:InvoiceLine[1]";
        assertEquals("2", valor(xml, primera + "/cbc:InvoicedQuantity"));
        assertEquals("NIU", valor(xml, primera + "/cbc:InvoicedQuantity/@unitCode"));
        assertEquals("60.17", valor(xml, primera + "/cbc:LineExtensionAmount"));
        assertEquals("35.5", valor(xml, primera + "/cac:PricingReference/cac:AlternativeConditionPrice/cbc:PriceAmount"));
        assertEquals("10.83", valor(xml, primera + "/cac:TaxTotal/cbc:TaxAmount"));
        assertEquals("18.00", valor(xml, primera + "/cac:TaxTotal/cac:TaxSubtotal/cac:TaxCategory/cbc:Percent"));
        assertEquals("30.0847457627", valor(xml, primera + "/cac:Price/cbc:PriceAmount"));
        assertEquals("P01", valor(xml, primera + "/cac:Item/cac:SellersItemIdentification/cbc:ID"));
        assertEquals("2", valor(xml, "/f:Invoice/cac:InvoiceLine[2]/cbc:ID"));
        assertEquals("3.3898305085", valor(xml, "/f:Invoice/cac:InvoiceLine[2]/cac:Price/cbc:PriceAmount"));
        assertEquals(0, nodos(xml, "/f:Invoice/cac:InvoiceLine[2]/cac:Item/cac:SellersItemIdentification").getLength());
        assertEquals(0, nodos(xml, "//*[substring(local-name(), string-length(local-name()) - 5) = 'Amount'][not(@currencyID='PEN')]")
                .getLength());
    }

    @Test
    void escribeLosHijosDeLaFacturaEnElOrdenDeUbl() throws Exception {
        Document xml = generar(DatosDePrueba.factura(item(Afectacion.GRAVADO)));

        assertEquals(List.of("UBLExtensions", "UBLVersionID", "CustomizationID", "ID", "IssueDate", "IssueTime",
                "InvoiceTypeCode", "DocumentCurrencyCode", "Signature", "AccountingSupplierParty", "AccountingCustomerParty",
                "PaymentTerms", "TaxTotal", "LegalMonetaryTotal", "InvoiceLine"), hijos(xml, "/f:Invoice"));
        assertEquals("Contado", valor(xml, "/f:Invoice/cac:PaymentTerms/cbc:PaymentMeansID"));
        assertEquals("#SignSUNAT",
                valor(xml, "/f:Invoice/cac:Signature/cac:DigitalSignatureAttachment/cac:ExternalReference/cbc:URI"));
        assertEquals(List.of("ID", "AddressTypeCode", "CityName", "CountrySubentity", "District", "AddressLine", "Country"),
                hijos(xml, "//cac:RegistrationAddress"));
        assertEquals(List.of("ID", "InvoicedQuantity", "LineExtensionAmount", "PricingReference", "TaxTotal", "Item", "Price"),
                hijos(xml, "/f:Invoice/cac:InvoiceLine"));
    }

    @Test
    void laBoletaDeClientesVariosNoLlevaFormaDePago() throws Exception {
        Document xml = generar(DatosDePrueba.boleta(item(Afectacion.GRAVADO)));

        assertEquals("03", valor(xml, "/f:Invoice/cbc:InvoiceTypeCode"));
        assertEquals("B001-25", valor(xml, "/f:Invoice/cbc:ID"));
        assertEquals(0, nodos(xml, "/f:Invoice/cac:PaymentTerms").getLength());
        String cliente = "/f:Invoice/cac:AccountingCustomerParty/cac:Party";
        assertEquals("-", valor(xml, cliente + "/cac:PartyIdentification/cbc:ID"));
        assertEquals("-", valor(xml, cliente + "/cac:PartyIdentification/cbc:ID/@schemeID"));
        assertEquals("CLIENTES VARIOS", valor(xml, cliente + "/cac:PartyLegalEntity/cbc:RegistrationName"));
    }

    @Test
    void separaLosSubtotalesPorAfectacionEnElOrdenDelCatalogo() throws Exception {
        Document xml = generar(DatosDePrueba.boleta(
                DatosDePrueba.item(null, "Inafecto", "2", "1.25", Afectacion.INAFECTO),
                DatosDePrueba.item(null, "Gravado", "1", "11.80", Afectacion.GRAVADO),
                DatosDePrueba.item(null, "Exonerado", "1", "5.00", Afectacion.EXONERADO)));

        String subtotal = "/f:Invoice/cac:TaxTotal/cac:TaxSubtotal";
        assertEquals(3, nodos(xml, subtotal).getLength());
        assertEquals("1.80", valor(xml, "/f:Invoice/cac:TaxTotal/cbc:TaxAmount"));
        assertEquals("10.00", valor(xml, subtotal + "[1]/cbc:TaxableAmount"));
        assertEquals("1.80", valor(xml, subtotal + "[1]/cbc:TaxAmount"));
        assertEquals("1000", valor(xml, subtotal + "[1]/cac:TaxCategory/cac:TaxScheme/cbc:ID"));
        assertEquals("5.00", valor(xml, subtotal + "[2]/cbc:TaxableAmount"));
        assertEquals("0.00", valor(xml, subtotal + "[2]/cbc:TaxAmount"));
        assertEquals("9997", valor(xml, subtotal + "[2]/cac:TaxCategory/cac:TaxScheme/cbc:ID"));
        assertEquals("2.50", valor(xml, subtotal + "[3]/cbc:TaxableAmount"));
        assertEquals("FRE", valor(xml, subtotal + "[3]/cac:TaxCategory/cac:TaxScheme/cbc:TaxTypeCode"));
        assertEquals("17.50", valor(xml, "/f:Invoice/cac:LegalMonetaryTotal/cbc:LineExtensionAmount"));
        assertEquals("19.30", valor(xml, "/f:Invoice/cac:LegalMonetaryTotal/cbc:PayableAmount"));

        String exonerado = "/f:Invoice/cac:InvoiceLine[3]/cac:TaxTotal/cac:TaxSubtotal/cac:TaxCategory";
        assertEquals("18.00", valor(xml, exonerado + "/cbc:Percent"));
        assertEquals("20", valor(xml, exonerado + "/cbc:TaxExemptionReasonCode"));
        assertEquals("10", valor(xml, "/f:Invoice/cac:InvoiceLine[2]/cac:Price/cbc:PriceAmount"));
    }

    @Test
    void omiteLosSubtotalesSinValorDeVentaYElNombreComercialVacio() throws Exception {
        Comprobante boleta = DatosDePrueba.boleta(item(Afectacion.EXONERADO));
        Document sinNombre = DocumentosXml.parsear(generador.generar(boleta, DatosDePrueba.emisor("")));
        Document conNombre = DocumentosXml.parsear(generador.generar(boleta, DatosDePrueba.emisor("La Ñusta")));

        assertEquals(1, nodos(sinNombre, "/f:Invoice/cac:TaxTotal/cac:TaxSubtotal").getLength());
        assertEquals(0, nodos(sinNombre, "//cac:AccountingSupplierParty/cac:Party/cac:PartyName").getLength());
        assertEquals("La Ñusta", valor(conNombre, "//cac:AccountingSupplierParty/cac:Party/cac:PartyName/cbc:Name"));
    }

    @Test
    void conservaLosCaracteresEspecialesEnUtf8() throws Exception {
        String descripcion = "Ají & \"rocoto\" <picante> de la señora Peña";
        byte[] bytes = generador.generar(
                DatosDePrueba.boleta(DatosDePrueba.item(null, descripcion, "1", "10", Afectacion.GRAVADO)),
                DatosDePrueba.emisor(null));

        assertTrue(new String(bytes, StandardCharsets.UTF_8).startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>"));
        Document xml = DocumentosXml.parsear(bytes);
        assertEquals(descripcion, valor(xml, "//cac:Item/cbc:Description"));
        assertEquals("PICANTERÍA ÑUSTA S.A.C.", valor(xml, "//cac:AccountingSupplierParty//cac:PartyLegalEntity/cbc:RegistrationName"));
    }

    private static Item item(Afectacion afectacion) {
        return DatosDePrueba.item(null, "Menú", "1", "11.80", afectacion);
    }

    private Document generar(Comprobante comprobante) throws Exception {
        return DocumentosXml.parsear(generador.generar(comprobante, DatosDePrueba.emisor(null)));
    }

    private static String valor(Document xml, String ruta) throws XPathExpressionException {
        NodeList encontrados = nodos(xml, ruta);
        assertEquals(1, encontrados.getLength(), ruta);
        return encontrados.item(0).getTextContent();
    }

    private static List<String> hijos(Document xml, String ruta) throws XPathExpressionException {
        NodeList encontrados = nodos(xml, ruta + "/*");
        List<String> nombres = new ArrayList<>();
        for (int i = 0; i < encontrados.getLength(); i++) {
            Node nodo = encontrados.item(i);
            nombres.add(nodo.getLocalName());
        }
        return nombres;
    }

    private static NodeList nodos(Document xml, String ruta) throws XPathExpressionException {
        XPath xpath = XPathFactory.newInstance().newXPath();
        xpath.setNamespaceContext(new Prefijos());
        return (NodeList) xpath.evaluate(ruta, xml, XPathConstants.NODESET);
    }

    private static final class Prefijos implements NamespaceContext {

        @Override
        public String getNamespaceURI(String prefijo) {
            return switch (prefijo) {
                case "f" -> "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
                case "cac" -> DocumentosXml.CAC;
                case "cbc" -> DocumentosXml.CBC;
                default -> XMLConstants.NULL_NS_URI;
            };
        }

        @Override
        public String getPrefix(String espacio) {
            return null;
        }

        @Override
        public Iterator<String> getPrefixes(String espacio) {
            return List.<String>of().iterator();
        }
    }
}
