package com.codeanywhere.dto;

public record LanguageInfo(
        String key,
        String label,
        String version,
        String extension,
        String monacoLang
) {
}
