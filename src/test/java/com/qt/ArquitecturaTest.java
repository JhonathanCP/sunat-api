package com.qt;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** Las dependencias apuntan hacia el dominio. */
class ArquitecturaTest {

    private static final JavaClasses CLASES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.qt");

    @Test
    void elDominioNoDependeDeOtrasCapasNiDelFramework() {
        noClasses().that().resideInAPackage("com.qt.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.qt.application..", "com.qt.api..", "com.qt.infrastructure..", "jakarta..", "io.quarkus..")
                .check(CLASES);
    }

    @Test
    void laAplicacionNoDependeDeSusAdaptadores() {
        noClasses().that().resideInAPackage("com.qt.application..")
                .should().dependOnClassesThat().resideInAnyPackage("com.qt.api..", "com.qt.infrastructure..")
                .check(CLASES);
    }

    @Test
    void laApiNoDependeDeLaInfraestructura() {
        noClasses().that().resideInAPackage("com.qt.api..")
                .should().dependOnClassesThat().resideInAPackage("com.qt.infrastructure..")
                .check(CLASES);
    }
}
