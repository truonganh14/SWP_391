package com.dineaura;

import com.dineaura.ratelimit.RateLimiter;
import com.dineaura.security.PlanGuardInterceptor;
import com.dineaura.service.AdminUserService;
import com.dineaura.service.AuthService;
import com.dineaura.service.BranchService;
import com.dineaura.service.DashboardService;
import com.dineaura.service.EmailService;
import com.dineaura.service.PasswordService;
import com.dineaura.service.PlanPaymentService;
import com.dineaura.service.PlanRegistrationService;
import com.dineaura.service.PlanService;
import com.dineaura.service.RestaurantService;
import com.dineaura.service.StaffAccountService;
import com.dineaura.service.SubscriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiem tra toan bo bean (controller, service, repository, interceptor) khoi tao duoc va cac ten method truy van
 * (findByIsDeletedFalse..., existsBy...) hop le. Khong can MongoDB that: tro toi cong khong ton tai,
 * tat tao index luc khoi dong, tat Socket.IO va bo qua viec seed Super Admin.
 */
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=mongodb://localhost:1/dineaura_test?serverSelectionTimeoutMS=300&connectTimeoutMS=300",
        "spring.data.mongodb.auto-index-creation=false",
        "app.socket.enabled=false",
        "ADMIN_EMAIL=",
        "ADMIN_PASSWORD="
})
class DineauraContextTest {

    @Autowired
    ApplicationContext context;

    @Test
    void workflow1BeansAreWired() {
        assertThat(context.getBean(PlanService.class)).isNotNull();
        assertThat(context.getBean(RestaurantService.class)).isNotNull();
        assertThat(context.getBean(BranchService.class)).isNotNull();
        assertThat(context.getBean(SubscriptionService.class)).isNotNull();
        assertThat(context.getBean(PlanRegistrationService.class)).isNotNull();
        assertThat(context.getBean(PlanPaymentService.class)).isNotNull();
        assertThat(context.getBean(DashboardService.class)).isNotNull();
    }

    @Test
    void accountAndSecurityBeansAreWired() {
        assertThat(context.getBean(AuthService.class)).isNotNull();
        assertThat(context.getBean(PasswordService.class)).isNotNull();
        assertThat(context.getBean(StaffAccountService.class)).isNotNull();
        assertThat(context.getBean(AdminUserService.class)).isNotNull();
        assertThat(context.getBean(EmailService.class)).isNotNull();
        assertThat(context.getBean(RateLimiter.class)).isNotNull();
        assertThat(context.getBean(PlanGuardInterceptor.class)).isNotNull();
    }
}
