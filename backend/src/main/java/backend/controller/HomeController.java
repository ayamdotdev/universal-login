package backend.controller;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import java.security.Principal;
import java.util.Collections;
import java.util.Map;

@Secured(SecurityRule.IS_AUTHENTICATED)
@Controller("/api/protected/home")
public class HomeController {

    @Get
    public Map<String, Object> index(Principal principal) {
        return Collections.singletonMap("username", principal.getName());
    }
}
