package com.skybook.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.GeneralCodingRules;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.skybook", importOptions = {ImportOption.DoNotIncludeTests.class})
public class ArchitectureRulesTest {

    @ArchTest
    static final ArchRule domainShouldNotDependOnSpringWebOrJpa =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("org.springframework.web..", "jakarta.persistence..");

    @ArchTest
    static final ArchRule domainShouldNotDependOnInfrastructureOrPresentation =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "..infrastructure..",
                            "com.skybook.airports.presentation..",
                            "com.skybook.authentication.presentation..",
                            "com.skybook.boardingpasses.presentation..",
                            "com.skybook.currency.presentation..",
                            "com.skybook.flights.presentation..",
                            "com.skybook.payments.presentation..",
                            "com.skybook.reservations.presentation..",
                            "com.skybook.seats.presentation..",
                            "com.skybook.users.presentation.."
                    );

    @ArchTest
    static final ArchRule presentationShouldNotDependOnInfrastructure =
            noClasses()
                    .that().resideInAPackage("..presentation..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule applicationShouldNotDependOnFeaturePresentation =
            noClasses()
                    .that().resideInAPackage("..application..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(
                            "com.skybook.airports.presentation..",
                            "com.skybook.authentication.presentation..",
                            "com.skybook.boardingpasses.presentation..",
                            "com.skybook.currency.presentation..",
                            "com.skybook.flights.presentation..",
                            "com.skybook.payments.presentation..",
                            "com.skybook.reservations.presentation..",
                            "com.skybook.seats.presentation..",
                            "com.skybook.users.presentation.."
                    );

    @ArchTest
    static final ArchRule controllersMustResideInPresentationAndBeRestControllers =
            classes()
                    .that().haveSimpleNameEndingWith("Controller")
                    .and().areNotInterfaces()
                    .should().resideInAPackage("..presentation..")
                    .andShould().beAnnotatedWith(RestController.class);

    @ArchTest
    static final ArchRule controllersMustNotBeTransactional =
            classes()
                    .that().resideInAPackage("..presentation..")
                    .should().notBeAnnotatedWith(Transactional.class);

    @ArchTest
    static final ArchRule domainAggregatesMustBeImmutableWithoutPublicSetters =
            classes()
                    .that().haveSimpleName("FlightInfo")
                    .or().haveSimpleName("FlightSeat")
                    .or().haveSimpleName("Reservation")
                    .or().haveSimpleName("UserAccount")
                    .or().haveSimpleName("BoardingPass")
                    .or().haveSimpleName("FxRate")
                    .or().haveSimpleName("Airport")
                    .or().haveSimpleName("Aircraft")
                    .or().haveSimpleName("Airline")
                    .or().haveSimpleName("PaymentRecord")
                    .should(new ArchCondition<JavaClass>("not declare public setter methods") {
                        @Override
                        public void check(JavaClass item, ConditionEvents events) {
                            for (JavaMethod method : item.getAllMethods()) {
                                if (method.getName().startsWith("set")
                                        && method.getModifiers().contains(JavaModifier.PUBLIC)) {
                                    events.add(SimpleConditionEvent.violated(
                                            method, "Public setter exposed on immutable domain model: " + method.getFullName()
                                    ));
                                }
                            }
                        }
                    });

    @ArchTest
    static final ArchRule jpaEntitiesMustResideInInfrastructureOrOutbox =
            classes()
                    .that().haveSimpleNameEndingWith("JpaEntity")
                    .should().resideInAnyPackage("..infrastructure..", "..shared.outbox..");

    @ArchTest
    static final ArchRule noFieldInjectionInProductionCode =
            GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    @ArchTest
    static final ArchRule noStandardStreamsInProductionCode =
            GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    @ArchTest
    static final ArchRule useCasesMustResideInApplicationAndBeAnnotatedService =
            classes()
                    .that().haveSimpleNameEndingWith("UseCase")
                    .should().resideInAPackage("..application..")
                    .andShould().beAnnotatedWith(Service.class);

    @ArchTest
    static final ArchRule domainServicesMustBeAnnotatedService =
            classes()
                    .that().haveSimpleNameEndingWith("QueryService")
                    .or().haveSimpleNameEndingWith("SearchService")
                    .or().haveSimpleNameEndingWith("ProfileService")
                    .or().haveSimpleNameEndingWith("MapService")
                    .or().haveSimpleName("FxRateService")
                    .should().beAnnotatedWith(Service.class);

    @ArchTest
    static final ArchRule sharedEventsMustNotDependOnWebPresentationOrInfrastructure =
            noClasses()
                    .that().resideInAPackage("com.skybook.shared.events..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..infrastructure..", "..presentation..", "org.springframework.web..");

    @ArchTest
    static final ArchRule securityFiltersMustExtendOncePerRequestFilter =
            classes()
                    .that().resideInAPackage("com.skybook.shared.security..")
                    .and().haveSimpleNameEndingWith("Filter")
                    .should().beAssignableTo(OncePerRequestFilter.class);
}
