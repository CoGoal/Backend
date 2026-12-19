package edu.stankin.cogoalmain.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

public final class DemoDepositMode implements Condition {
    public static boolean enabled(Environment env) {
        return env.matchesProfiles("demo-deposits")
                && !env.getProperty("app.pact.payment-events", Boolean.class, false);
    }

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return enabled(context.getEnvironment());
    }
}
