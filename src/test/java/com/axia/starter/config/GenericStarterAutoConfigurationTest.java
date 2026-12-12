package com.axia.starter.config;

import com.axia.starter.errors.GenericErrorHandler;
import com.axia.starter.specification.GenericSpecificationBuilder;
import com.axia.starter.tenant.TenantResolver;
import com.axia.starter.tenant.web.TenantWebFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class GenericStarterAutoConfigurationTest {

    private final AutoConfigurations autoConfigurations = AutoConfigurations.of(GenericStarterAutoConfiguration.class);

    @Test
    void createsSpecificationBuilderOutsideAWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(autoConfigurations)
                .run(context -> {
                    assertThat(context).hasSingleBean(GenericSpecificationBuilder.class);
                    assertThat(context).doesNotHaveBean(GenericErrorHandler.class);
                });
    }

    @Test
    void createsErrorHandlerOnlyForReactiveWebApplications() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(autoConfigurations)
                .run(context -> {
                    assertThat(context).hasSingleBean(GenericSpecificationBuilder.class);
                    assertThat(context).hasSingleBean(GenericErrorHandler.class);
                });
    }

    @Test
    void backsOffWhenUserBeansArePresent() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(autoConfigurations)
                .withUserConfiguration(UserConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(GenericSpecificationBuilder.class);
                    assertThat(context).hasSingleBean(GenericErrorHandler.class);
                    assertThat(context.getBean(GenericSpecificationBuilder.class)).isSameAs(UserConfiguration.BUILDER);
                    assertThat(context.getBean(GenericErrorHandler.class)).isSameAs(UserConfiguration.HANDLER);
                });
    }

    @Test
    void registersTheTenantFilterOnlyWhenTheApplicationResolvesTenants() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(autoConfigurations)
                .run(context -> assertThat(context).doesNotHaveBean(TenantWebFilter.class));

        new ReactiveWebApplicationContextRunner()
                .withConfiguration(autoConfigurations)
                .withBean(TenantResolver.class, () -> exchange -> Mono.just("acme"))
                .run(context -> assertThat(context).hasSingleBean(TenantWebFilter.class));
    }

    @Test
    void importsTheAutoConfigurationFromTheSpringFactoriesResource() throws Exception {
        try (var input = getClass().getClassLoader().getResourceAsStream(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
            assertThat(input).isNotNull();
            assertThat(new String(input.readAllBytes()))
                    .contains(GenericStarterAutoConfiguration.class.getName());
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class UserConfiguration {

        private static final GenericSpecificationBuilder BUILDER = new GenericSpecificationBuilder();
        private static final GenericErrorHandler HANDLER = new GenericErrorHandler();

        @Bean
        GenericSpecificationBuilder customSpecificationBuilder() {
            return BUILDER;
        }

        @Bean
        GenericErrorHandler customErrorHandler() {
            return HANDLER;
        }
    }
}
