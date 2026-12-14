package es.uclm.esi.iso2.client;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Client Architecture Fitness Rules (D-017 Contract Boundary & MVC Separation)")
class ClientArchitectureTest {

    private static final JavaClasses CLIENT_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("es.uclm.esi.iso2.client");

    @Test
    @DisplayName("client module depends only on common-contracts, never directly on server classes (D-017)")
    void clientMustNotDependOnServerImplementations() {
        noClasses()
                .that().resideInAPackage("es.uclm.esi.iso2.client..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("es.uclm.esi.iso2.server..", "java.sql..")
                .check(CLIENT_CLASSES);
    }

    @Test
    @DisplayName("client controllers must not depend on top-level JFrame window containers")
    void controllersMustNotDependOnTopLevelWindowFrames() {
        noClasses()
                .that().resideInAPackage("es.uclm.esi.iso2.client.controller..")
                .should().dependOnClassesThat()
                .areAssignableTo(javax.swing.JFrame.class)
                .check(CLIENT_CLASSES);
    }
}
