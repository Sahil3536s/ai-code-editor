package com.codeanywhere.controller;

import com.codeanywhere.dto.LanguageInfo;
import com.codeanywhere.service.LanguageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LanguageController {

    private final LanguageService languageService;

    public LanguageController(LanguageService languageService) {
        this.languageService = languageService;
    }

    @GetMapping("/languages")
    public Map<String, List<LanguageInfo>> getLanguages() {
        return Map.of("languages", languageService.getSupportedLanguages());
    }
}
