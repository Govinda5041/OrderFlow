package dev.orderflow.api;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Profile("api")
@RestController
class LoginPage {
    private final String template;

    LoginPage() throws IOException {
        template = new ClassPathResource("login.html").getContentAsString(StandardCharsets.UTF_8);
    }

    @GetMapping(value = "/login", produces = MediaType.TEXT_HTML_VALUE)
    String signIn(CsrfToken token, @RequestParam(required = false) String error) {
        return template.replace("{{csrf}}", token.getToken())
                .replace("{{message}}", error == null ? "" : "Check your account and password.");
    }
}
