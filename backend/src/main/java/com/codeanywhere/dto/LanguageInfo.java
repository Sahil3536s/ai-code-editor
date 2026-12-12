package com.codeanywhere.dto;

public record LanguageInfo(
        String key,
        String label,
        String extension,
        String monacoLang
) {
}
