package es.uclm.esi.iso2.server;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Architecture Fitness Rules (D-017 & AGENTS.md Tier Separation)")
class ArchitectureFitnessTest {

    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("es.uclm.esi.iso2.common", "es.uclm.esi.iso2.server");

    @Test
    @DisplayName("common-contracts remains isolated from server, client, Swing/AWT, and SQL packages")
    void commonContractsMustNotDependOnOuterLayers() {
        noClasses()
                .that().resideInAPackage("es.uclm.esi.iso2.common..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "es.uclm.esi.iso2.server..",
                        "es.uclm.esi.iso2.client..",
                        "javax.swing..",
                        "java.awt..",
                        "java.sql..")
                .check(PRODUCTION_CLASSES);
    }

    @Test
    @DisplayName("server layer must never import presentation (Swing/AWT) or client packages (AGENTS.md §3)")
    void serverMustNotDependOnPresentationOrClient() {
        noClasses()
                .that().resideInAPackage("es.uclm.esi.iso2.server..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "javax.swing..",
                        "java.awt..",
                        "es.uclm.esi.iso2.client..",
                        "java.sql..")
                .check(PRODUCTION_CLASSES);
    }
}
