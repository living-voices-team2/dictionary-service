package com.livingvoices.dictionaryservice.entry;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class EntryFlowTests {
    @Container @ServiceConnection
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean RecordingAccess access;

    @BeforeEach
    void prepare() {
        jdbc.sql("TRUNCATE dictionary_entry RESTART IDENTITY").update();
        for (String role : List.of("committee", "learner", "unrelated")) {
            when(decoder.decode(role)).thenReturn(Jwt.withTokenValue(role)
                    .header("alg", "RS256").subject(role + "-subject").claim("roles", List.of(role)).build());
        }
        when(access.permits(10, "committee")).thenReturn(true);
        when(access.permits(20, "committee")).thenReturn(true);
        when(access.permits(10, "learner")).thenReturn(true);
    }

    ResultActions create(String word, int recording, String role) throws Exception {
        return mvc.perform(post("/entries").header("Authorization", "Bearer " + role)
                .contentType("application/json").content("""
                    {"word":"%s","translation":"meaning","recordingId":%d,"transcriptionId":3,
                     "dictionaryUserId":"untrusted-body-value"}
                    """.formatted(word, recording)));
    }

    @Test
    void createsWithAuthenticatedOwnershipAndValidSourceReferences() throws Exception {
        create("  River  ", 10, "committee").andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1)).andExpect(jsonPath("$.word").value("River"))
                .andExpect(jsonPath("$.recordingId").value(10)).andExpect(jsonPath("$.transcriptionId").value(3))
                .andExpect(jsonPath("$.dictionaryUserId").value("committee-subject"));
        mvc.perform(get("/entries/1").header("Authorization", "Bearer learner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.translation").value("meaning"));
    }

    @Test
    void rejectsInvalidAndUnauthorizedWrites() throws Exception {
        mvc.perform(post("/entries").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        create("word", 10, "learner").andExpect(status().isForbidden());
        create("word", 99, "committee").andExpect(status().isForbidden());
        create(" ", 10, "committee").andExpect(status().isBadRequest());
        create("word", -1, "committee").andExpect(status().isBadRequest());
        mvc.perform(get("/entries").header("Authorization", "Bearer unrelated")).andExpect(status().isForbidden());
        mvc.perform(get("/entries").header("Authorization", "Bearer committee"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void filtersBrowseAndLiteralWordSearchAndEnforcesRevocationOnTheNextRequest() throws Exception {
        create("River", 10, "committee").andExpect(status().isCreated());
        create("Riverbank", 20, "committee").andExpect(status().isCreated());
        create("Sky", 10, "committee").andExpect(status().isCreated());
        mvc.perform(get("/entries").header("Authorization", "Bearer learner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/entries").param("query", "IVE").header("Authorization", "Bearer learner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].word").value("River"));
        mvc.perform(get("/entries").param("query", "%").header("Authorization", "Bearer learner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        when(access.permits(10, "learner")).thenReturn(false);
        mvc.perform(get("/entries/1").header("Authorization", "Bearer learner")).andExpect(status().isNotFound());
        mvc.perform(get("/entries").header("Authorization", "Bearer learner"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
}
