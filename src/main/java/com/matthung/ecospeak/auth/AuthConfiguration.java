package com.matthung.ecospeak.auth;

import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;

@Configuration(proxyBeanMethods = false)
public class AuthConfiguration {
    @Bean
    static BeanFactoryPostProcessor validateAuthentication(Environment environment) {
        return beanFactory -> {
            if (!environment.getProperty("ecospeak.auth.enabled", Boolean.class, false)) {
                return;
            }
            for (String name : new String[] {"GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"}) {
                if (environment.getProperty(name, "").isBlank()) {
                    throw new BeanInitializationException(name + " is required when authentication is enabled");
                }
            }
            String url = environment.getProperty("spring.datasource.url", "");
            if (!url.startsWith("jdbc:postgresql:")) {
                throw new BeanInitializationException(
                        "Authentication requires durable PostgreSQL; use local-auth or prod with DB_URL");
            }
        };
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebSecurity
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebSecurity {
        @Bean
        @ConditionalOnProperty(name = "ecospeak.auth.enabled", havingValue = "true")
        ClientRegistrationRepository googleRegistration(Environment environment) {
            var registration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(environment.getRequiredProperty("GOOGLE_CLIENT_ID"))
                    .clientSecret(environment.getRequiredProperty("GOOGLE_CLIENT_SECRET"))
                    .scope("openid", "email", "profile")
                    .build();
            return new InMemoryClientRegistrationRepository(registration);
        }

        @Bean
        @Order(1)
        SecurityFilterChain accountSecurity(HttpSecurity http, Environment environment,
                AccountService accounts) throws Exception {
            http.securityMatcher("/api/auth/**", "/oauth2/**", "/login/oauth2/**")
                    .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                    .csrf(Customizer.withDefaults())
                    .requestCache(cache -> cache.disable())
                    .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                    .logout(logout -> logout.logoutUrl("/api/auth/logout")
                            .deleteCookies("JSESSIONID")
                            .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
            if (environment.getProperty("ecospeak.auth.enabled", Boolean.class, false)) {
                var delegate = new OidcUserService();
                http.oauth2Login(login -> login
                        .userInfoEndpoint(info -> info.oidcUserService(request -> {
                            var user = delegate.loadUser(request);
                            try {
                                accounts.register(user.getSubject(), user.getEmail(),
                                        user.getFullName(), user.getPicture());
                            } catch (RegistrationFullException failure) {
                                throw new OAuth2AuthenticationException(
                                        new OAuth2Error("registration_full"), "Registration is full");
                            } catch (RuntimeException failure) {
                                throw new OAuth2AuthenticationException(
                                        new OAuth2Error("account_unavailable"), "Account registration failed");
                            }
                            return user;
                        }))
                        .defaultSuccessUrl("/index.html", true)
                        .failureHandler((request, response, failure) -> {
                            new SecurityContextLogoutHandler().logout(request, response,
                                    SecurityContextHolder.getContext().getAuthentication());
                            String error = failure instanceof OAuth2AuthenticationException oauth
                                    && "registration_full".equals(oauth.getError().getErrorCode())
                                    ? "registration_full" : "sign_in_failed";
                            response.sendRedirect("/index.html?authError=" + error);
                        }));
            }
            return http.build();
        }

        @Bean
        @Order(2)
        SecurityFilterChain publicFeatures(HttpSecurity http, CurrentAccount accounts) throws Exception {
            return http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                    .addFilterBefore(new LearningAccountFilter(accounts),
                            org.springframework.security.web.csrf.CsrfFilter.class)
                    .csrf(csrf -> csrf.requireCsrfProtectionMatcher(request ->
                            request.getRequestURI().substring(request.getContextPath().length())
                                    .startsWith("/api/dialogs")
                                    && !java.util.Set.of("GET", "HEAD", "OPTIONS", "TRACE")
                                            .contains(request.getMethod())))
                    .requestCache(cache -> cache.disable())
                    .logout(logout -> logout.disable())
                    .build();
        }
    }
}
