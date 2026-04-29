package backend.controller;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.core.io.ResourceResolver;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.server.types.files.StreamedFile;
import io.micronaut.security.annotation.Secured;
import io.micronaut.security.rules.SecurityRule;
import java.net.URI;
import java.util.Optional;

@Secured(SecurityRule.IS_ANONYMOUS)
@Controller
public class SpaController {

    private final ResourceResolver resourceResolver;

    public SpaController(ResourceResolver resourceResolver) {
        this.resourceResolver = resourceResolver;
    }

    @Get("/")
    public HttpResponse<?> root() {
        return HttpResponse.redirect(URI.create("/ui/"));
    }

    @Get("/ui{/path:[^\\.]*}")
    public Optional<StreamedFile> index(@Nullable String path) {
        return resourceResolver.getResource("classpath:public/index.html")
                .map(StreamedFile::new);
    }
}
