package com.itsblyo.turnosalud.agenda;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Si alguien mezcla las capas, la compilación falla: la arquitectura no depende de la memoria. */
@AnalyzeClasses(packages = "com.itsblyo.turnosalud.agenda", importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaTest {

    @ArchTest
    static final ArchRule elDominioSoloConoceJava = classes().that().resideInAPackage("..dominio..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("..dominio..", "java..");

    @ArchTest
    static final ArchRule laAplicacionNoConoceLaInfraestructura = noClasses().that().resideInAPackage("..aplicacion..")
            .should().dependOnClassesThat().resideInAnyPackage("..infraestructura..", "org.springframework.web..",
                    "org.springframework.jdbc..", "org.springframework.data..");
}
