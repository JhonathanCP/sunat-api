package com.qt.domain;

/** Textos que terminan en el XML: sin saltos de línea ni caracteres de control, que SUNAT rechaza. */
public final class Texto {

    private Texto() {
    }

    /** Une espacios y caracteres de control en un solo espacio. Un nulo se trata como vacío. */
    public static String normalizar(String valor) {
        return valor == null ? "" : valor.replaceAll("[\\s\\p{Cntrl}]+", " ").strip();
    }

    /** Normaliza y exige entre {@code minimo} y {@code maximo} caracteres. */
    public static String exigir(String campo, String valor, int minimo, int maximo) {
        String texto = normalizar(valor);
        if (texto.length() < minimo || texto.length() > maximo) {
            throw new ReglaNegocioException("TEXTO_INVALIDO",
                    "El campo " + campo + " debe tener entre " + minimo + " y " + maximo + " caracteres");
        }
        return texto;
    }
}
