package com.qt.infrastructure.sunat;

import com.qt.application.puerto.GeneradorXml;
import com.qt.domain.comprobante.Adquirente;
import com.qt.domain.comprobante.Afectacion;
import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.comprobante.Item;
import com.qt.domain.comprobante.Linea;
import com.qt.domain.comprobante.TipoComprobante;
import com.qt.domain.comprobante.Totales;
import com.qt.domain.emisor.Direccion;
import com.qt.domain.emisor.Emisor;
import jakarta.enterprise.context.ApplicationScoped;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import org.w3c.dom.Element;

/**
 * Factura y boleta en UBL 2.1. UBL define cada elemento como una secuencia: el orden
 * en que se escriben los hijos es parte del formato.
 */
@ApplicationScoped
public class GeneradorUbl implements GeneradorXml {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final BigDecimal CERO = new BigDecimal("0.00");

    @Override
    public byte[] generar(Comprobante comprobante, Emisor emisor) {
        EscritorUbl ubl = new EscritorUbl(comprobante.moneda().name());
        Element factura = ubl.raiz();
        ubl.ext(ubl.ext(ubl.ext(factura, "UBLExtensions"), "UBLExtension"), "ExtensionContent");
        cabecera(ubl, comprobante);
        referenciaFirma(ubl, emisor);
        emisor(ubl, emisor);
        adquirente(ubl, comprobante.adquirente());
        if (comprobante.numero().tipo() == TipoComprobante.FACTURA) {
            formaDePago(ubl);
        }
        impuestos(ubl, comprobante.totales());
        importes(ubl, comprobante.totales());
        int orden = 1;
        for (Linea linea : comprobante.lineas()) {
            linea(ubl, orden++, linea, comprobante);
        }
        return ubl.serializar();
    }

    private void cabecera(EscritorUbl ubl, Comprobante comprobante) {
        Element factura = ubl.raiz();
        ubl.cbc(factura, "UBLVersionID", "2.1");
        ubl.cbc(factura, "CustomizationID", "2.0");
        ubl.cbc(factura, "ID", comprobante.numero().toString());
        ubl.cbc(factura, "IssueDate", comprobante.emision().toLocalDate().toString());
        ubl.cbc(factura, "IssueTime", comprobante.emision().format(HORA));
        // listID es el tipo de operación (catálogo 51): 0101, venta interna.
        ubl.cbc(factura, "InvoiceTypeCode", comprobante.numero().tipo().codigo()).setAttribute("listID", "0101");
        ubl.cbc(factura, "DocumentCurrencyCode", comprobante.moneda().name());
    }

    private void referenciaFirma(EscritorUbl ubl, Emisor emisor) {
        Element firma = ubl.cac(ubl.raiz(), "Signature");
        ubl.cbc(firma, "ID", emisor.ruc().valor());
        Element firmante = ubl.cac(firma, "SignatoryParty");
        ubl.cbc(ubl.cac(firmante, "PartyIdentification"), "ID", emisor.ruc().valor());
        ubl.cbc(ubl.cac(firmante, "PartyName"), "Name", emisor.razonSocial());
        Element adjunto = ubl.cac(firma, "DigitalSignatureAttachment");
        ubl.cbc(ubl.cac(adjunto, "ExternalReference"), "URI", "#" + FirmadorXmlDsig.ID_FIRMA);
    }

    private void emisor(EscritorUbl ubl, Emisor emisor) {
        Element parte = ubl.cac(ubl.cac(ubl.raiz(), "AccountingSupplierParty"), "Party");
        ubl.cbc(ubl.cac(parte, "PartyIdentification"), "ID", emisor.ruc().valor()).setAttribute("schemeID", "6");
        if (tieneTexto(emisor.nombreComercial())) {
            ubl.cbc(ubl.cac(parte, "PartyName"), "Name", emisor.nombreComercial());
        }
        Element legal = ubl.cac(parte, "PartyLegalEntity");
        ubl.cbc(legal, "RegistrationName", emisor.razonSocial());
        direccion(ubl, ubl.cac(legal, "RegistrationAddress"), emisor.direccion());
    }

    private void direccion(EscritorUbl ubl, Element destino, Direccion direccion) {
        ubl.cbc(destino, "ID", direccion.ubigeo());
        ubl.cbc(destino, "AddressTypeCode", direccion.codigoEstablecimiento());
        ubl.cbc(destino, "CityName", direccion.provincia());
        ubl.cbc(destino, "CountrySubentity", direccion.departamento());
        ubl.cbc(destino, "District", direccion.distrito());
        ubl.cbc(ubl.cac(destino, "AddressLine"), "Line", direccion.detalle());
        ubl.cbc(ubl.cac(destino, "Country"), "IdentificationCode", "PE");
    }

    private void adquirente(EscritorUbl ubl, Adquirente adquirente) {
        Element parte = ubl.cac(ubl.cac(ubl.raiz(), "AccountingCustomerParty"), "Party");
        ubl.cbc(ubl.cac(parte, "PartyIdentification"), "ID", adquirente.numeroDocumento())
                .setAttribute("schemeID", adquirente.tipoDocumento().codigo());
        ubl.cbc(ubl.cac(parte, "PartyLegalEntity"), "RegistrationName", adquirente.nombre());
    }

    /** SUNAT la exige en las facturas; el servicio solo vende al contado. */
    private void formaDePago(EscritorUbl ubl) {
        Element terminos = ubl.cac(ubl.raiz(), "PaymentTerms");
        ubl.cbc(terminos, "ID", "FormaPago");
        ubl.cbc(terminos, "PaymentMeansID", "Contado");
    }

    private void impuestos(EscritorUbl ubl, Totales totales) {
        Element total = ubl.cac(ubl.raiz(), "TaxTotal");
        ubl.importe(total, "TaxAmount", totales.igv());
        for (Afectacion afectacion : Afectacion.values()) {
            BigDecimal base = totales.valorVenta(afectacion);
            if (base.signum() > 0) {
                Element subtotal = ubl.cac(total, "TaxSubtotal");
                ubl.importe(subtotal, "TaxableAmount", base);
                ubl.importe(subtotal, "TaxAmount", afectacion == Afectacion.GRAVADO ? totales.igv() : CERO);
                tributo(ubl, ubl.cac(subtotal, "TaxCategory"), afectacion);
            }
        }
    }

    private void importes(EscritorUbl ubl, Totales totales) {
        Element importes = ubl.cac(ubl.raiz(), "LegalMonetaryTotal");
        ubl.importe(importes, "LineExtensionAmount", totales.valorVenta());
        ubl.importe(importes, "TaxInclusiveAmount", totales.total());
        ubl.importe(importes, "PayableAmount", totales.total());
    }

    private void linea(EscritorUbl ubl, int orden, Linea linea, Comprobante comprobante) {
        Item item = linea.item();
        Element detalle = ubl.cac(ubl.raiz(), "InvoiceLine");
        ubl.cbc(detalle, "ID", String.valueOf(orden));
        ubl.cbc(detalle, "InvoicedQuantity", item.cantidad().toPlainString()).setAttribute("unitCode", item.unidadMedida());
        ubl.importe(detalle, "LineExtensionAmount", linea.valorVenta());

        Element referencia = ubl.cac(ubl.cac(detalle, "PricingReference"), "AlternativeConditionPrice");
        ubl.importe(referencia, "PriceAmount", item.precioUnitario());
        ubl.cbc(referencia, "PriceTypeCode", "01");

        Element total = ubl.cac(detalle, "TaxTotal");
        ubl.importe(total, "TaxAmount", linea.igv());
        Element subtotal = ubl.cac(total, "TaxSubtotal");
        ubl.importe(subtotal, "TaxableAmount", linea.valorVenta());
        ubl.importe(subtotal, "TaxAmount", linea.igv());
        Element categoria = ubl.cac(subtotal, "TaxCategory");
        // Las reglas 2992 y 3102 exigen la tasa también en exonerados e inafectos.
        ubl.cbc(categoria, "Percent", comprobante.tasa().total().toPlainString());
        ubl.cbc(categoria, "TaxExemptionReasonCode", item.afectacion().codigo());
        tributo(ubl, categoria, item.afectacion());

        Element producto = ubl.cac(detalle, "Item");
        ubl.cbc(producto, "Description", item.descripcion());
        if (tieneTexto(item.codigo())) {
            ubl.cbc(ubl.cac(producto, "SellersItemIdentification"), "ID", item.codigo());
        }
        ubl.importe(ubl.cac(detalle, "Price"), "PriceAmount", linea.valorUnitario().stripTrailingZeros());
    }

    private void tributo(EscritorUbl ubl, Element categoria, Afectacion afectacion) {
        Element esquema = ubl.cac(categoria, "TaxScheme");
        ubl.cbc(esquema, "ID", afectacion.codigoTributo());
        ubl.cbc(esquema, "Name", afectacion.nombreTributo());
        ubl.cbc(esquema, "TaxTypeCode", afectacion.tipoTributo());
    }

    private static boolean tieneTexto(String valor) {
        return valor != null && !valor.isEmpty();
    }
}
