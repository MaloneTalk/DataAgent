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
package io.github.malonetalk.infrastructure.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.malonetalk.annotation.CliOperation;
import jakarta.validation.Validation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RestController;

class CliOperationRegistryTest {

    @Test
    void allAnnotatedControllerMethodsCanBeRegistered() throws Exception {
        var context = new StaticApplicationContext();
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        int annotatedMethods = 0;
        for (BeanDefinition definition :
                scanner.findCandidateComponents("io.github.malonetalk.controller")) {
            String className = definition.getBeanClassName();
            if (className == null) {
                continue;
            }
            Class<?> controllerClass = Class.forName(className);
            for (Method method : controllerClass.getDeclaredMethods()) {
                if (AnnotatedElementUtils.findMergedAnnotation(method, CliOperation.class)
                        != null) {
                    annotatedMethods++;
                }
            }
            context.getBeanFactory()
                    .registerSingleton(className, instantiateWithoutDependencies(controllerClass));
        }
        context.refresh();
        var registry =
                new CliOperationRegistry(
                        context,
                        new ObjectMapper().registerModule(new JavaTimeModule()),
                        Validation.buildDefaultValidatorFactory().getValidator());
        registry.afterSingletonsInstantiated();
        assertFalse(annotatedMethods == 0, "Expected at least one @CliOperation method");
        assertFalse(registry.list().isEmpty(), "Registered operations must not be empty");
    }

    private Object instantiateWithoutDependencies(Class<?> controllerClass) throws Exception {
        Constructor<?> constructor = controllerClass.getDeclaredConstructors()[0];
        ReflectionUtils.makeAccessible(constructor);
        return constructor.newInstance(new Object[constructor.getParameterCount()]);
    }
}
