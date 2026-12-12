package com.codeanywhere.controller;

import com.codeanywhere.dto.AiRequest;
import com.codeanywhere.dto.AiResponse;
import com.codeanywhere.service.GeminiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final GeminiService geminiService;

    public AiController(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    @PostMapping("/chat")
    public ResponseEntity<AiResponse> chat(@RequestBody(required = false) AiRequest request) {
        return ResponseEntity.ok(geminiService.chat(request));
    }

    @PostMapping("/explain")
    public ResponseEntity<AiResponse> explain(@RequestBody(required = false) AiRequest request) {
        return ResponseEntity.ok(geminiService.explain(request));
    }

    @PostMapping("/debug")
    public ResponseEntity<AiResponse> debug(@RequestBody(required = false) AiRequest request) {
        return ResponseEntity.ok(geminiService.debug(request));
    }

    @PostMapping("/optimize")
    public ResponseEntity<AiResponse> optimize(@RequestBody(required = false) AiRequest request) {
        return ResponseEntity.ok(geminiService.optimize(request));
    }

    @PostMapping("/generate-tests")
    public ResponseEntity<AiResponse> generateTests(@RequestBody(required = false) AiRequest request) {
        return ResponseEntity.ok(geminiService.generateTests(request));
    }
}
