package edu.stankin.cogoalmain;

import edu.stankin.cogoalmain.config.DemoDepositMode;
import edu.stankin.cogoalmain.web.controllers.DemoDepositController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class DemoDepositDisabledTest {
    @Test void noDemoEndpointByDefault(@Autowired ApplicationContext context) {
        assertThat(context.getBeansOfType(DemoDepositController.class)).isEmpty();
        assertThat(DemoDepositMode.enabled(context.getEnvironment())).isFalse();
    }

    @Test void paymentAdapterDisablesDemoMode() {
        var env = new MockEnvironment().withProperty("app.pact.payment-events", "true");
        env.setActiveProfiles("demo-deposits");
        assertThat(DemoDepositMode.enabled(env)).isFalse();
    }
}
