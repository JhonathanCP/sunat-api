package com.qt.infrastructure.sunat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** El ZIP en el que viajan el comprobante y su constancia. */
final class ArchivoZip {

    static final int DESCOMPRIMIDO_MAXIMO = 5 * 1024 * 1024;

    private ArchivoZip() {
    }

    static byte[] comprimir(String nombreEntrada, byte[] contenido) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(salida)) {
            zip.putNextEntry(new ZipEntry(nombreEntrada));
            zip.write(contenido);
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo comprimir " + nombreEntrada, e);
        }
        return salida.toByteArray();
    }

    /** Primer XML del ZIP. La constancia de SUNAT suele traer además una carpeta vacía. */
    static byte[] extraerXml(byte[] zip) throws IOException {
        int disponible = DESCOMPRIMIDO_MAXIMO;
        try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry actual = entrada.getNextEntry(); actual != null; actual = entrada.getNextEntry()) {
                // También se cuentan las entradas que se saltan: saltarlas obliga a descomprimirlas.
                byte[] contenido = entrada.readNBytes(disponible + 1);
                if (contenido.length > disponible) {
                    throw new IOException("El ZIP descomprimido supera el límite de 5 MB");
                }
                disponible -= contenido.length;
                if (!actual.isDirectory() && actual.getName().toLowerCase(Locale.ROOT).endsWith(".xml")) {
                    return contenido;
                }
            }
        }
        throw new IOException("El ZIP no contiene ningún XML");
    }
}
