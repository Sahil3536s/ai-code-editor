package com.codeanywhere.model;

import java.util.List;
import java.util.function.Supplier;

public record LanguageConfig(
        String id,
        String label,
        String runtimeVersion,
        String extension,
        String filename,
        String monacoLang,
        String dockerImage,
        Supplier<List<String>> runCommandSupplier,
        boolean isWeb,
        String pistonLanguage,
        String pistonVersion
) {
    public List<String> runCommand() {
        return runCommandSupplier != null ? runCommandSupplier.get() : List.of();
    }
}
