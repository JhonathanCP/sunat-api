package com.qt.application.puerto;

public interface FirmadorXml {

    XmlFirmado firmar(byte[] xml, CertificadoDigital certificado);
}
