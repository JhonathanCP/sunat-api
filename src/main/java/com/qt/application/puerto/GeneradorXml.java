package com.qt.application.puerto;

import com.qt.domain.comprobante.Comprobante;
import com.qt.domain.emisor.Emisor;

/** Construye el XML UBL 2.1 sin firmar, con el espacio reservado para la firma. */
public interface GeneradorXml {

    byte[] generar(Comprobante comprobante, Emisor emisor);
}
