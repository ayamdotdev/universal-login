package backend.controller;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.annotation.Body;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import io.micronaut.security.token.generator.TokenGenerator;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Secured(SecurityRule.IS_ANONYMOUS)
@Controller("/api/public/auth/saml")
public class SamlController {

    private static final Logger LOG = LoggerFactory.getLogger(SamlController.class);
    private final TokenGenerator tokenGenerator;

    public SamlController(TokenGenerator tokenGenerator) {
        this.tokenGenerator = tokenGenerator;
    }

    @Get("/generic/redirect")
    public HttpResponse<?> samlGenericRedirect() {
        return samlRedirect(
                env("SAML_IDP_SSO_URL", "https://your-idp.example.com/saml/sso"),
                env("SAML_SP_ENTITY_ID", "universal-login"),
                env("SAML_SP_ACS_URL", "http://localhost:8080/api/public/auth/saml/generic/acs"));
    }

    @Get("/entra-id/redirect")
    public HttpResponse<?> samlEntraIdRedirect() {
        return samlRedirect(
                env("ENTRA_SAML_IDP_SSO_URL", "https://login.microsoftonline.com/your-tenant-id/saml2"),
                env("ENTRA_SAML_SP_ENTITY_ID", "universal-login"),
                env("ENTRA_SAML_SP_ACS_URL", "http://localhost:8080/api/public/auth/saml/entra-id/acs"));
    }

    private HttpResponse<?> samlRedirect(String idpSsoUrl, String spEntityId, String acsUrl) {
        String relayState = generateRelayState();
        String samlRequest = buildAuthnRequest(spEntityId, acsUrl, idpSsoUrl);
        String encoded = Base64.getEncoder().encodeToString(
                samlRequest.getBytes(StandardCharsets.UTF_8));

        String redirectUrl = idpSsoUrl
                + "?SAMLRequest=" + urlEncode(encoded)
                + "&RelayState=" + urlEncode(relayState);

        LOG.info("SAML redirect to IdP: {}", idpSsoUrl);
        return HttpResponse.redirect(URI.create(redirectUrl));
    }

    @Post(value = "/generic/acs", consumes = {"application/x-www-form-urlencoded"})
    public HttpResponse<?> genericAcs(
            @QueryValue(value = "SAMLResponse", defaultValue = "") String samlResponseGet,
            @Body String body) {
        return assertionConsumerService(samlResponseGet, body);
    }

    @Post(value = "/entra-id/acs", consumes = {"application/x-www-form-urlencoded"})
    public HttpResponse<?> entraIdAcs(
            @QueryValue(value = "SAMLResponse", defaultValue = "") String samlResponseGet,
            @Body String body) {
        return assertionConsumerService(samlResponseGet, body);
    }

    private HttpResponse<?> assertionConsumerService(String samlResponseGet, String body) {
        LOG.info("SAML ACS received");

        String samlResponse = samlResponseGet;
        if ((samlResponse == null || samlResponse.isBlank()) && body != null) {
            for (String param : body.split("&")) {
                if (param.startsWith("SAMLResponse=")) {
                    samlResponse = java.net.URLDecoder.decode(
                            param.substring(13), StandardCharsets.UTF_8);
                    break;
                }
            }
        }

        if (samlResponse == null || samlResponse.isBlank()) {
            return HttpResponse.badRequest(Map.of("error", "Missing SAMLResponse"));
        }

        String username = extractUsernameFromSamlResponse(samlResponse);

        if (username == null) {
            return HttpResponse.unauthorized()
                    .body(Map.of("error", "Failed to extract identity from SAML response"));
        }

        Map<String, Object> claims = Map.of(
                "sub", username,
                "roles", List.of("ROLE_SAML"),
                "auth_provider", "saml"
        );

        Optional<String> token = tokenGenerator.generateToken(claims);
        if (token.isPresent()) {
            return HttpResponse.ok(Map.of(
                    "access_token", token.get(),
                    "token_type", "bearer",
                    "username", username
            ));
        }

        return HttpResponse.serverError(Map.of("error", "Token generation failed"));
    }

    private String buildAuthnRequest(String spEntityId, String acsUrl, String destination) {
        String id = "_" + generateRelayState();
        return "<samlp:AuthnRequest xmlns:samlp=\"urn:oasis:names:tc:SAML:2.0:protocol\" "
                + "xmlns:saml=\"urn:oasis:names:tc:SAML:2.0:assertion\" "
                + "ID=\"" + id + "\" "
                + "Version=\"2.0\" "
                + "IssueInstant=\"" + java.time.Instant.now().toString() + "\" "
                + "AssertionConsumerServiceURL=\"" + acsUrl + "\" "
                + "Destination=\"" + destination + "\">"
                + "<saml:Issuer>" + spEntityId + "</saml:Issuer>"
                + "</samlp:AuthnRequest>";
    }

    private String extractUsernameFromSamlResponse(String samlResponse) {
        try {
            String decoded = new String(Base64.getDecoder().decode(samlResponse),
                    StandardCharsets.UTF_8);
            LOG.debug("SAML Response (decoded, first 500 chars): {}",
                    decoded.substring(0, Math.min(decoded.length(), 500)));

            int nameIdStart = decoded.indexOf("<NameID>");
            int nameIdEnd = decoded.indexOf("</NameID>");
            if (nameIdStart >= 0 && nameIdEnd > nameIdStart) {
                return decoded.substring(nameIdStart + 8, nameIdEnd).trim();
            }

            int attrStart = decoded.indexOf("NameIdentifier");
            if (attrStart >= 0) {
                int valueStart = decoded.indexOf(">", attrStart) + 1;
                int valueEnd = decoded.indexOf("<", valueStart);
                if (valueEnd > valueStart) {
                    return decoded.substring(valueStart, valueEnd).trim();
                }
            }

            LOG.warn("Could not extract username from SAML response");
            return null;
        } catch (Exception e) {
            LOG.error("Failed to parse SAML response", e);
            return null;
        }
    }

    private String generateRelayState() {
        SecureRandom random = new SecureRandom();
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String env(String key, String defaultValue) {
        String val = System.getenv(key);
        return (val != null && !val.isBlank()) ? val : defaultValue;
    }
}
