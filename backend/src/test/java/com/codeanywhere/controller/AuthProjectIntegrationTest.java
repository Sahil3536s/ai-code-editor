package com.codeanywhere.controller;

import com.codeanywhere.service.DockerExecutionService;
import com.codeanywhere.service.GeminiService;
import com.codeanywhere.service.PistonExecutionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.rate-limit.enabled=false"
})
class AuthProjectIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private DockerExecutionService dockerExecutionService;

    @MockBean
    private PistonExecutionService pistonExecutionService;

    @MockBean
    private GeminiService geminiService;

    private String registerAndGetToken(String username, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s","password":"%s"}
                                """.formatted(username, email, password)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.username").value(username))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void registersLogsInValidatesJwtAndRejectsUnauthenticatedAccess() throws Exception {
        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorType").value("UNAUTHORIZED"));

        String token = registerAndGetToken("dev_alice", "alice1@example.com", "StrongPass123!");

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("dev_alice"))
                .andExpect(jsonPath("$.email").value("alice1@example.com"));

        // Duplicate email returns 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"other_alice","email":"alice1@example.com","password":"StrongPass123!"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorType").value("CONFLICT"));

        // Login with valid credentials succeeds
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"alice1@example.com","password":"StrongPass123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Login with bad password fails with 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"alice1@example.com","password":"WrongPassword!"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void performsProjectAndFileCrudAndEnforcesOwnershipAuthorization() throws Exception {
        String ownerToken = registerAndGetToken("owner_user", "owner@example.com", "StrongPass123!");
        String otherToken = registerAndGetToken("other_user", "other@example.com", "StrongPass123!");

        // Create project
        MvcResult createProjectRes = mockMvc.perform(post("/api/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Algo Lab","description":"Python sorting experiments"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Algo Lab"))
                .andReturn();
        String projectId = objectMapper.readTree(createProjectRes.getResponse().getContentAsString()).get("id").asText();

        // Add file
        MvcResult addFileRes = mockMvc.perform(post("/api/projects/" + projectId + "/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"main.py","filePath":"src/main.py","content":"print('hello')"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filePath").value("src/main.py"))
                .andReturn();
        String fileId = objectMapper.readTree(addFileRes.getResponse().getContentAsString()).get("id").asText();

        // Duplicate file path returns 409 Conflict
        mockMvc.perform(post("/api/projects/" + projectId + "/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"main.py","filePath":"src/main.py","content":"dup"}
                                """))
                .andExpect(status().isConflict());

        // Path traversal rejected with 400
        mockMvc.perform(post("/api/projects/" + projectId + "/files")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"evil.py","filePath":"../evil.py","content":"x"}
                                """))
                .andExpect(status().isBadRequest());

        // Ownership enforcement: another user cannot read, update, delete, or add files
        mockMvc.perform(get("/api/projects/" + projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorType").value("FORBIDDEN"));

        mockMvc.perform(put("/api/projects/" + projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Hijacked","description":"nope"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/projects/" + projectId + "/files/" + fileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        // Owner reads, updates file, updates project, deletes file, deletes project
        mockMvc.perform(get("/api/projects/" + projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.files.length()").value(1));

        mockMvc.perform(put("/api/projects/" + projectId + "/files/" + fileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"main.py","filePath":"src/main.py","content":"print('updated')"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("print('updated')"));

        mockMvc.perform(put("/api/projects/" + projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Algo Lab v2","description":"Updated"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Algo Lab v2"));

        mockMvc.perform(delete("/api/projects/" + projectId + "/files/" + fileId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/projects/" + projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        MvcResult listAfterDelete = mockMvc.perform(get("/api/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(listAfterDelete.getResponse().getContentAsString()).size()).isZero();
    }

    @Test
    void globalExceptionHandlerHandlesMalformedJsonInvalidUuidAndNotFound() throws Exception {
        String token = registerAndGetToken("err_user", "err@example.com", "StrongPass123!");

        mockMvc.perform(post("/api/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorType").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/projects/not-a-uuid")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorType").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/projects/00000000-0000-0000-0000-000000000001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorType").value("NOT_FOUND"));
    }

    @Test
    void allowsBrowserOriginPutAndDeleteProjectAndFileMutations() throws Exception {
        String token = registerAndGetToken("cors_user", "cors@example.com", "StrongPass123!");
        String origin = "http://localhost:5173";

        MvcResult createdProject = mockMvc.perform(post("/api/projects")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"CorsProject","description":"Desc"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(createdProject.getResponse().getContentAsString()).get("id").asText();

        MvcResult createdFile = mockMvc.perform(post("/api/projects/" + projectId + "/files")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"main.py","filePath":"main.py","content":"print(1)"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String fileId = objectMapper.readTree(createdFile.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/projects/" + projectId + "/files/" + fileId)
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fileName":"app.py","filePath":"app.py","content":"print(2)"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("app.py"));

        mockMvc.perform(put("/api/projects/" + projectId)
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"CorsRenamed","description":"Updated"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("CorsRenamed"));

        mockMvc.perform(delete("/api/projects/" + projectId + "/files/" + fileId)
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/projects/" + projectId)
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
    }
}
