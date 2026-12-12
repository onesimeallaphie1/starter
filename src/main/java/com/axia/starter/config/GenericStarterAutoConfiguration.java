package com.axia.starter.config;

import com.axia.starter.errors.GenericErrorHandler;
import com.axia.starter.specification.GenericSpecificationBuilder;
import com.axia.starter.tenant.TenantResolver;
import com.axia.starter.tenant.web.TenantWebFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Enregistre les beans par défaut du starter.
 *
 * <p>Les deux sont conditionnels à l'absence d'un bean du même type : exposer le
 * sien suffit à les remplacer.
 */
@AutoConfiguration
public class GenericStarterAutoConfiguration {

    /**
     * Instanciée par Spring ; la configuration ne porte pas d'état.
     */
    public GenericStarterAutoConfiguration() {
    }

    /**
     * Constructeur de critères R2DBC à partir d'un arbre de filtres.
     *
     * @return une instance sans état, partageable
     */
    @Bean
    @ConditionalOnMissingBean
    public GenericSpecificationBuilder genericSpecificationBuilder() {
        return new GenericSpecificationBuilder();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.web.reactive.DispatcherHandler")
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    static class ReactiveWebConfiguration {

        /**
         * Traduction des exceptions du starter en {@code ProblemDetail}.
         *
         * <p>Enregistré uniquement en application WebFlux : le gestionnaire s'appuie
         * sur des types du binder WebFlux.
         *
         * @return le gestionnaire d'erreurs du starter
         */
        @Bean
        @ConditionalOnMissingBean
        GenericErrorHandler genericErrorHandler() {
            return new GenericErrorHandler();
        }

        /**
         * Filtre qui place le tenant de chaque requête dans le contexte Reactor.
         * Actif seulement si l'application déclare un {@link TenantResolver}.
         *
         * @param resolver résolution du tenant fournie par l'application
         * @return le filtre web
         */
        @Bean
        @ConditionalOnBean(TenantResolver.class)
        @ConditionalOnMissingBean
        TenantWebFilter tenantWebFilter(TenantResolver resolver) {
            return new TenantWebFilter(resolver);
        }
    }
}
