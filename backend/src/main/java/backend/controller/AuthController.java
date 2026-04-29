package backend.controller;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Get;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.authentication.AuthenticationRequest;
import io.micronaut.security.authentication.AuthenticationResponse;
import io.micronaut.security.authentication.Authenticator;
import io.micronaut.security.rules.SecurityRule;
import io.micronaut.security.token.generator.TokenGenerator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

@Secured(SecurityRule.IS_ANONYMOUS)
@Controller("/api/public/auth")
public class AuthController {

    private static final Logger LOG = LoggerFactory.getLogger(AuthController.class);
    private final Authenticator authenticator;
    private final TokenGenerator tokenGenerator;
    private final Map<String, Object> providers;

    public AuthController(Authenticator authenticator, TokenGenerator tokenGenerator) {
        this.authenticator = authenticator;
        this.tokenGenerator = tokenGenerator;

        boolean ldapEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("LDAP_ENABLED", "false"));
        boolean adEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("AD_ENABLED", "false"));
        boolean samlEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("SAML_ENABLED", "false"));
        boolean entraSamlEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("ENTRA_SAML_ENABLED", "false"));
        boolean oidcEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("OIDC_ENABLED", "false"));
        boolean entraOidcEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("ENTRA_OIDC_ENABLED", "false"));
        boolean githubOidcEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("GITHUB_OIDC_ENABLED", "false"));
        boolean gitlabOidcEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("GITLAB_OIDC_ENABLED", "false"));

        this.providers = new LinkedHashMap<>();
        providers.put("local", Map.of("enabled", true, "label", "Username / Password", "type", "form"));
        providers.put("ldap", Map.of("enabled", ldapEnabled, "label", "AD / LDAP", "type", "form"));
        providers.put("windows-ad", Map.of("enabled", adEnabled, "label", "Windows Active Directory", "type", "form"));
        providers.put("saml", Map.of("enabled", samlEnabled, "label", "SAML", "type", "redirect"));
        providers.put("entra-id-saml", Map.of("enabled", entraSamlEnabled, "label", "Microsoft Entra ID (SAML)", "type", "redirect"));
        providers.put("oidc", Map.of("enabled", oidcEnabled, "label", "OpenID Connect", "type", "redirect"));
        providers.put("entra-id-oidc", Map.of("enabled", entraOidcEnabled, "label", "Microsoft Entra ID (OIDC)", "type", "redirect"));
        providers.put("github", Map.of("enabled", githubOidcEnabled, "label", "GitHub", "type", "redirect"));
        providers.put("gitlab", Map.of("enabled", gitlabOidcEnabled, "label", "GitLab", "type", "redirect"));

        LOG.info("Auth providers initialized: {}", providers);
    }

    @Get("/providers")
    public Map<String, Object> getProviders() {
        return Map.copyOf(providers);
    }

    @Post("/login/ldap")
    public Publisher<HttpResponse<Map<String, Object>>> loginLdap(
            @Body Map<String, String> body,
            HttpRequest<?> request) {
        String username = body.get("username");
        String password = body.get("password");

        AuthenticationRequest<String, String> authRequest =
                new AuthenticationRequest<>() {
                    @Override
                    public String getIdentity() { return username; }
                    @Override
                    public String getSecret() { return password; }
                };

        Publisher<AuthenticationResponse> publisher =
                authenticator.authenticate(request, authRequest);

        return Mono.from(publisher).map(authResponse -> {
            if (authResponse.isAuthenticated()) {
                String name = authResponse.getAuthentication().get().getName();
                var roles = authResponse.getAuthentication().get().getRoles();
                var attrs = authResponse.getAuthentication().get().getAttributes();

                Map<String, Object> claims = Map.of(
                    "sub", name,
                    "roles", roles,
                    "auth_provider", attrs.getOrDefault("auth_provider", "ldap")
                );
                Optional<String> token = tokenGenerator.generateToken(claims);
                if (token.isPresent()) {
                    return HttpResponse.ok(Map.of(
                        "access_token", token.get(),
                        "token_type", "bearer"
                    ));
                }
                return HttpResponse.<Map<String, Object>>unauthorized()
                        .body(Map.of("error", "Token generation failed"));
            }
            return HttpResponse.<Map<String, Object>>unauthorized()
                    .body(Map.of("error", "Invalid credentials"));
        });
    }
}
