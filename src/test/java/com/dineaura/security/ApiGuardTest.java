package com.dineaura.security;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** SEC-03, BR0-4: moi API tru nhom cong khai phai co @PreAuthorize tren method hoac tren controller. */
class ApiGuardTest {
    /** Cong khai theo constitution; API khach dung guestToken qua GuestAuthInterceptor, webhook kiem chu ky HMAC. */
    private static final Set<String> PUBLIC_CONTROLLERS = Set.of("RootController", "AuthController", "CustomerController",
            "GuestPaymentController");

    @Test
    void everyNonPublicEndpointDeclaresPreAuthorize() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<String> unguarded = new ArrayList<>();
        int checked = 0;
        for (var candidate : scanner.findCandidateComponents("com.dineaura")) {
            Class<?> controller = Class.forName(candidate.getBeanClassName());
            if (PUBLIC_CONTROLLERS.contains(controller.getSimpleName())) continue;
            for (Method method : controller.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null || String.join(",", mapping.path()).endsWith("/casso/webhook")) continue;
                checked++;
                if (AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class) == null
                        && AnnotatedElementUtils.findMergedAnnotation(controller, PreAuthorize.class) == null) {
                    unguarded.add(controller.getSimpleName() + "#" + method.getName());
                }
            }
        }
        assertThat(unguarded).isEmpty();
        assertThat(checked).isGreaterThan(100);
    }
}
