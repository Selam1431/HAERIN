package org.yearup.controllers;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

// Same rules as WebSecurityConfig, without the JWT filter. The real filter
// chain is covered by the MySQL integration tests.
@TestConfiguration
@EnableWebSecurity
@EnableMethodSecurity
class RecipeApiTestSecurity
{
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception
    {
        return http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth ->
                        auth.anyRequest().permitAll())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(
                                (request, response, ex) ->
                                        response.sendError(401))
                        .accessDeniedHandler(
                                (request, response, ex) ->
                                        response.sendError(403)))
                .build();
    }
}
