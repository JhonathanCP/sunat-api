package com.qt.domain.emisor;

import com.qt.domain.ReglaNegocioException;

/** Registro Único de Contribuyentes, con su dígito verificador comprobado. */
public record Ruc(String valor) {

    private static final int[] PESOS = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};
    private static final int MODULO = 11;

    public Ruc {
        if (valor == null || !valor.matches("\\d{11}") || digitoVerificador(valor) != Character.digit(valor.charAt(10), 10)) {
            throw new ReglaNegocioException("RUC_INVALIDO", "El RUC no es válido: " + valor);
        }
    }

    private static int digitoVerificador(String valor) {
        int suma = 0;
        for (int i = 0; i < PESOS.length; i++) {
            suma += PESOS[i] * Character.digit(valor.charAt(i), 10);
        }
        return (MODULO - suma % MODULO) % 10;
    }

    @Override
    public String toString() {
        return valor;
    }
}
