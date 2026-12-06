package com.vitalink.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Bounded-context boundaries enforced as tests: the architecture in docs/architecture.md can't
 * silently rot, because a dependency that crosses a boundary the wrong way fails the build.
 */
@AnalyzeClasses(packages = "com.vitalink", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainContextsAreFreeOfCycles = slices()
            .matching("com.vitalink.(patient|device|telemetry|alerting|notification|engagement|shared)..")
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule domainNeverDependsOnApiLayer = noClasses()
            .that().resideInAnyPackage("com.vitalink.patient..", "com.vitalink.device..", "com.vitalink.telemetry..",
                    "com.vitalink.alerting..", "com.vitalink.notification..", "com.vitalink.engagement..", "com.vitalink.shared..")
            .should().dependOnClassesThat().resideInAnyPackage("com.vitalink.graphql..", "com.vitalink.fhir..", "com.vitalink.copilot..");

    @ArchTest
    static final ArchRule patientContextIsUpstreamOfEverything = noClasses()
            .that().resideInAPackage("com.vitalink.patient..")
            .should().dependOnClassesThat().resideInAnyPackage("com.vitalink.device..", "com.vitalink.telemetry..",
                    "com.vitalink.alerting..", "com.vitalink.notification..", "com.vitalink.engagement..");

    @ArchTest
    static final ArchRule clinicalRulesAndRagAlgorithmsAreFrameworkFree = classes()
            .that().haveSimpleNameStartingWith("ClinicalRule").or().haveSimpleName("RuleEngine").or().haveSimpleName("RiskScorer")
            .or().resideInAPackage("com.vitalink.copilot.rag..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "com.vitalink.alerting..",
                    "com.vitalink.telemetry..", "com.vitalink.patient..", "com.vitalink.copilot.rag..")
            .because("safety-critical logic must be testable and reviewable without Spring");

    @ArchTest
    static final ArchRule notificationsCarryNoPatientEntity = noClasses()
            .that().resideInAPackage("com.vitalink.notification..")
            .should().dependOnClassesThat().resideInAPackage("com.vitalink.patient..")
            .because("notifications follow HIPAA minimum-necessary: ids only, no demographics");

    @ArchTest
    static final ArchRule billingRulesAreFrameworkFree = classes()
            .that().haveSimpleNameStartingWith("Billing").or().haveSimpleName("PatientMonth")
            .or().haveSimpleName("EngagementSummary").or().haveSimpleName("EngagementStatus")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "com.vitalink.engagement..")
            .because("billing logic decides revenue and must be reviewable and testable without Spring or a database");

    @ArchTest
    static final ArchRule engagementIsALeafContext = noClasses()
            .that().resideInAnyPackage("com.vitalink.patient..", "com.vitalink.device..", "com.vitalink.telemetry..",
                    "com.vitalink.alerting..", "com.vitalink.notification..")
            .should().dependOnClassesThat().resideInAPackage("com.vitalink.engagement..")
            .because("engagement only reads other contexts, so it can be extracted into its own service");
}
