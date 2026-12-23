package com.qt.application.puerto;

/** Usuario SOL secundario con perfil de envío. Nunca el usuario principal del RUC. */
public record CredencialSol(String usuario, String clave) {

    @Override
    public String toString() {
        return "CredencialSol[" + usuario + "]";
    }
}
