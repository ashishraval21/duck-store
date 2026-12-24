package com.digitalharbor.duckstore;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Keeps the module boundaries of ADR-001 from eroding. */
@AnalyzeClasses(packages = "com.digitalharbor.duckstore", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule storeSeesOnlyTheWarehouseApi = noClasses()
            .that().resideInAPackage("..store..")
            .should().dependOnClassesThat().resideInAnyPackage("..warehouse.controller..",
                    "..warehouse.service..", "..warehouse.repository..", "..warehouse.entity..",
                    "..warehouse.dto..");

    @ArchTest
    static final ArchRule warehouseDoesNotKnowTheStore = noClasses()
            .that().resideInAPackage("..warehouse..")
            .should().dependOnClassesThat().resideInAPackage("..store..");

    @ArchTest
    static final ArchRule pricingIsFreeOfWebAndPersistence = noClasses()
            .that().resideInAnyPackage("..store.pricing..", "..store.packaging..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..",
                    "org.springframework.data..", "jakarta.persistence..");

    @ArchTest
    static final ArchRule entitiesStayBehindTheService = classes()
            .that().resideInAPackage("..warehouse.entity..")
            .should().onlyBeAccessed().byAnyPackage("..warehouse.entity..", "..warehouse.repository..",
                    "..warehouse.service..", "..warehouse.dto..");
}
