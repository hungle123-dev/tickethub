package io.tickethub.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Luật phụ thuộc giữa các tầng (ADR-0002). Vi phạm thì build đỏ, không cần người review phải nhớ.
 */
class LayerRulesTest {

  private static final JavaClasses PRODUCTION_CLASSES =
      new ClassFileImporter()
          .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("io.tickethub");

  @Test
  void domainDependsOnlyOnJdkAndItself() {
    classes()
        .that()
        .resideInAPackage("io.tickethub.domain..")
        .should()
        .onlyDependOnClassesThat()
        .resideInAnyPackage("java..", "io.tickethub.domain..")
        .check(PRODUCTION_CLASSES);
  }

  @Test
  void layersOnlyDependInward() {
    layeredArchitecture()
        .consideringOnlyDependenciesInLayers()
        .layer("Domain")
        .definedBy("io.tickethub.domain..")
        .layer("Application")
        .definedBy("io.tickethub.application..")
        .layer("Infrastructure")
        .definedBy("io.tickethub.infrastructure..")
        .layer("Cli")
        .definedBy("io.tickethub.cli..")
        .layer("CompositionRoot")
        .definedBy("io.tickethub")
        .whereLayer("CompositionRoot")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("Cli")
        .mayOnlyBeAccessedByLayers("CompositionRoot")
        .whereLayer("Infrastructure")
        .mayOnlyBeAccessedByLayers("CompositionRoot")
        .whereLayer("Application")
        .mayOnlyBeAccessedByLayers("Cli", "Infrastructure", "CompositionRoot")
        .check(PRODUCTION_CLASSES);
  }

  @Test
  void portsAreInterfacesGroupedByDirection() {
    classes()
        .that()
        .resideInAPackage("io.tickethub.application.port..")
        .and()
        .doNotHaveSimpleName("package-info")
        .should()
        .beInterfaces()
        .andShould()
        .resideInAnyPackage(
            "io.tickethub.application.port.driven..", "io.tickethub.application.port.driving..")
        .check(PRODUCTION_CLASSES);
  }

  @Test
  void packagesHaveNoCycles() {
    slices().matching("io.tickethub.(*)..").should().beFreeOfCycles().check(PRODUCTION_CLASSES);
  }
}
