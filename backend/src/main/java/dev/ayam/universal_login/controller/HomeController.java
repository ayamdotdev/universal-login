package dev.ayam.universal_login.controller;

import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/protected/home")
public class HomeController {

    @GetMapping
    public Map<String, Object> home(Principal principal) {
        return Map.of("username", principal.getName());
    }
}
