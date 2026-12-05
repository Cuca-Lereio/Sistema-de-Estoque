package br.com.sistemadeestoque.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SaudeController {
    @GetMapping("/api/saude")
    public Map<String, String> saude() {
        return Map.of("estado", "ativo");
    }
}
