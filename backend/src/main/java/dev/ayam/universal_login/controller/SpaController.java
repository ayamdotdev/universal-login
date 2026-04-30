package dev.ayam.universal_login.controller;

import java.net.URI;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SpaController {

    @GetMapping("/")
    public ResponseEntity<Void> root() {
        return ResponseEntity.status(302).location(URI.create("/ui/")).build();
    }

    @GetMapping(value = {"/ui", "/ui/"}, produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<?> spaRoot() {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(new ClassPathResource("public/index.html"));
    }
}
