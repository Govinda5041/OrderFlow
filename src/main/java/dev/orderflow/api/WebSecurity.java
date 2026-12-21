package dev.orderflow.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;


@Profile("api")
@Configuration
class WebSecurity {
    @Bean
    InMemoryUserDetailsManager shoppers(@Value("${ASHA_PASSWORD}") String asha,
                                       @Value("${RAVI_PASSWORD}") String ravi) {
        if (asha.isBlank() || ravi.isBlank() || asha.equals(ravi)) {
            throw new IllegalArgumentException("Set two different, non-empty demo passwords");
        }
        var encoder = new BCryptPasswordEncoder();
        return new InMemoryUserDetailsManager(
                User.withUsername("asha").password("{bcrypt}" + encoder.encode(asha)).roles("BUYER").build(),
                User.withUsername("ravi").password("{bcrypt}" + encoder.encode(ravi)).roles("BUYER").build());
    }

    @Bean
    SecurityFilterChain routes(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(rules -> rules
                        .requestMatchers("/style.css", "/mark.svg").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/", true).permitAll())
                .exceptionHandling(errors -> errors.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .build();
    }
}
