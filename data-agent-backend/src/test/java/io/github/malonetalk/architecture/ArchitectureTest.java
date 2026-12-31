/*
 * Copyright (C) 2026-2027 github.com/MaloneTalk
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 * limitations under the License.
 */
package io.github.malonetalk.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

/** 只检查生产字节码的分层契约，无需启动 Spring、数据库或外部服务。 */
class ArchitectureTest {
    private static final String BASE = "io.github.malonetalk";
    private static final JavaClasses PRODUCTION =
            new ClassFileImporter()
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                    .importPackages(BASE);

    @Test
    void packagesRemainAcyclicAtEveryBoundary() {
        assertAll(
                () ->
                        slices().matching(BASE + ".(*)..")
                                .should()
                                .beFreeOfCycles()
                                .check(PRODUCTION),
                () ->
                        slices().matching(BASE + ".service.(*)..")
                                .should()
                                .beFreeOfCycles()
                                .check(PRODUCTION),
                () ->
                        slices().matching(BASE + ".model.(*)..")
                                .should()
                                .beFreeOfCycles()
                                .check(PRODUCTION),
                () ->
                        slices().matching(BASE + ".(**)")
                                .should()
                                .beFreeOfCycles()
                                .check(PRODUCTION));
    }

    @Test
    void agentsDoNotDependOnInfrastructure() {
        noClasses()
                .that()
                .resideInAPackage(BASE + ".agent..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(BASE + ".infrastructure..")
                .check(PRODUCTION);
    }

    @Test
    void controllersDoNotBypassBusinessServices() {
        noClasses()
                .that()
                .resideInAPackage(BASE + ".controller..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        BASE + ".mapper..", BASE + ".model.po..", BASE + ".infrastructure..")
                .check(PRODUCTION);
    }

    @Test
    void infrastructureDoesNotDependOnBusinessLayers() {
        noClasses()
                .that()
                .resideInAPackage(BASE + ".infrastructure..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(BASE + ".service..", BASE + ".agent..", BASE + ".mapper..")
                .check(PRODUCTION);
    }

    @Test
    void helpersDoNotCoordinateServicesOrInfrastructure() {
        noClasses()
                .that()
                .resideInAPackage(BASE + ".helper..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(BASE + ".service..", BASE + ".infrastructure..")
                .check(PRODUCTION);
    }

    @Test
    void modelsKeepBusinessAndTransportBoundaries() {
        assertAll(
                () ->
                        noClasses()
                                .that()
                                .resideInAPackage(BASE + ".model..")
                                .should()
                                .dependOnClassesThat()
                                .resideInAnyPackage(BASE + ".service..", BASE + ".infrastructure..")
                                .check(PRODUCTION),
                () ->
                        noClasses()
                                .that()
                                .resideInAPackage(BASE + ".model.bo..")
                                .should()
                                .dependOnClassesThat()
                                .resideInAPackage(BASE + ".model.vo..")
                                .check(PRODUCTION));
    }

    @Test
    void servicesUseExplicitIdentityAndBusinessModels() {
        assertAll(
                () ->
                        noClasses()
                                .that()
                                .resideInAPackage(BASE + ".service..")
                                .should()
                                .dependOnClassesThat()
                                .haveFullyQualifiedName(BASE + ".model.holder.UserContextHolder")
                                .check(PRODUCTION),
                () ->
                        noClasses()
                                .that()
                                .resideInAPackage(BASE + ".service..")
                                .should()
                                .dependOnClassesThat()
                                .resideInAPackage(BASE + ".model.vo..")
                                .check(PRODUCTION),
                () ->
                        noClasses()
                                .that()
                                .resideInAPackage(BASE + ".service..")
                                .should()
                                .dependOnClassesThat()
                                .resideInAPackage(BASE + ".agent..")
                                .check(PRODUCTION));
    }

    @Test
    void serviceContractsAreInterfaces() {
        classes()
                .that()
                .resideInAPackage(BASE + ".service.*")
                .should()
                .beInterfaces()
                .check(PRODUCTION);
    }

    @Test
    void scheduledTasksUseServiceBoundaries() {
        assertAll(
                () ->
                        noClasses()
                                .that()
                                .resideInAPackage(BASE + ".task..")
                                .should()
                                .dependOnClassesThat()
                                .resideInAPackage(BASE + ".mapper..")
                                .check(PRODUCTION),
                () ->
                        noMethods()
                                .that()
                                .areDeclaredInClassesThat()
                                .resideOutsideOfPackage(BASE + ".task..")
                                .should()
                                .beAnnotatedWith(Scheduled.class)
                                .check(PRODUCTION));
    }

    @Test
    void implementationPackagesStayPrivate() {
        classes()
                .should(
                        new ArchCondition<JavaClass>(
                                "only reference implementation classes from their own package") {
                            @Override
                            public void check(JavaClass origin, ConditionEvents events) {
                                for (var dependency : origin.getDirectDependenciesFromSelf()) {
                                    String target = dependency.getTargetClass().getPackageName();
                                    boolean implementation =
                                            target.endsWith(".impl") || target.contains(".impl.");
                                    if (target.startsWith(BASE + ".")
                                            && implementation
                                            && !origin.getPackageName().equals(target)) {
                                        events.add(
                                                SimpleConditionEvent.violated(
                                                        dependency, dependency.getDescription()));
                                    }
                                }
                            }
                        })
                .check(PRODUCTION);
    }
}
