package com.qt.infrastructure.sunat;

import com.qt.application.puerto.CertificadoDigital;
import com.qt.application.puerto.FirmadorXml;
import com.qt.application.puerto.XmlFirmado;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.List;
import javax.xml.crypto.MarshalException;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureException;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/** Firma XMLDSig enveloped (RSA-SHA256) dentro del ext:ExtensionContent del comprobante. */
@ApplicationScoped
public class FirmadorXmlDsig implements FirmadorXml {

    /** El cac:Signature del comprobante apunta a este identificador. */
    static final String ID_FIRMA = "SignSUNAT";

    private static final String RSA_SHA256 = "http://www.w3.org/2001/04/xmldsig-more#rsa-sha256";

    @Override
    public XmlFirmado firmar(byte[] xml, CertificadoDigital certificado) {
        try {
            Document documento = DocumentosXml.parsear(xml);
            firmar(documento, certificado.clavePrivada(), certificado.certificado());
            quitarSaltos(documento, "SignatureValue");
            quitarSaltos(documento, "X509Certificate");
            String hash = documento.getElementsByTagNameNS(XMLSignature.XMLNS, "DigestValue").item(0).getTextContent();
            return new XmlFirmado(DocumentosXml.serializar(documento), hash);
        } catch (SAXException | IOException | GeneralSecurityException | MarshalException | XMLSignatureException e) {
            throw new IllegalStateException("No se pudo firmar el XML", e);
        }
    }

    private void firmar(Document documento, PrivateKey clave, X509Certificate certificado)
            throws GeneralSecurityException, MarshalException, XMLSignatureException {
        Node destino = documento.getElementsByTagNameNS(DocumentosXml.EXT, "ExtensionContent").item(0);
        if (destino == null) {
            throw new IllegalStateException("El XML no tiene ext:ExtensionContent para la firma");
        }
        XMLSignatureFactory fabrica = XMLSignatureFactory.getInstance("DOM");
        Reference documentoCompleto = fabrica.newReference("",
                fabrica.newDigestMethod(DigestMethod.SHA256, null),
                List.of(fabrica.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null)),
                null, null);
        SignedInfo firmado = fabrica.newSignedInfo(
                fabrica.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                fabrica.newSignatureMethod(RSA_SHA256, null),
                List.of(documentoCompleto));
        KeyInfoFactory claves = fabrica.getKeyInfoFactory();
        KeyInfo informacion = claves.newKeyInfo(List.of(claves.newX509Data(List.of(certificado))));

        DOMSignContext contexto = new DOMSignContext(clave, destino);
        contexto.setDefaultNamespacePrefix("ds");
        fabrica.newXMLSignature(firmado, informacion, null, ID_FIRMA, null).sign(contexto);
    }

    /**
     * Java parte el base64 en líneas con CRLF, que se serializa como {@code &#13;} y SUNAT lo objeta.
     * Se puede quitar después de firmar porque ninguno de estos dos nodos entra en lo firmado.
     */
    private void quitarSaltos(Document documento, String nombre) {
        NodeList nodos = documento.getElementsByTagNameNS(XMLSignature.XMLNS, nombre);
        for (int i = 0; i < nodos.getLength(); i++) {
            Node nodo = nodos.item(i);
            nodo.setTextContent(nodo.getTextContent().replace("\r", "").replace("\n", ""));
        }
    }
}
