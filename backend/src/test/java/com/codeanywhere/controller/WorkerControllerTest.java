package com.codeanywhere.controller;

import com.codeanywhere.model.ExecutionResult;
import com.codeanywhere.service.DockerExecutionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("worker")
@TestPropertySource(properties = {
        "app.execution.worker-enabled=true",
        "app.execution.worker-token=worker-test-secret"
})
class WorkerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DockerExecutionService dockerExecutionService;

    @Test
    void enforcesWorkerTokenOnInternalHealthAndExecute() throws Exception {
        when(dockerExecutionService.isAvailable()).thenReturn(true);
        when(dockerExecutionService.execute(any(), anyString(), anyString(), anyString()))
                .thenReturn(new ExecutionResult("w-1", "python", 0, "ok\n", "", false, 15L, "docker"));

        mockMvc.perform(get("/internal/health"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/health")
                        .header("X-Worker-Token", "wrong-token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/health")
                        .header("X-Worker-Token", "worker-test-secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("worker"))
                .andExpect(jsonPath("$.dockerAvailable").value(true));

        mockMvc.perform(post("/internal/execute")
                        .header("X-Worker-Token", "worker-test-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"executionId":"w-1","language":"python","code":"print('ok')","input":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.stdout").value("ok\n"));
    }
}
