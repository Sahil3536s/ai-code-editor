package com.codeanywhere.service;

import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.model.LanguageConfig;

public interface ExecutionWorker {

    ExecutionResult execute(
            LanguageConfig langConfig,
            String code,
            String stdinData,
            String executionId
    );

    boolean isAvailable();
}
