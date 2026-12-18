package com.pichincha.devops.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pichincha.devops.service.MessageDispatchService;

@WebMvcTest(DevOpsController.class)
@Import(MessageDispatchService.class)
class DevOpsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnExpectedJsonOnPost() throws Exception {
        String payload = """
                {
                  "message": "This is a test",
                  "to": "Juan Perez",
                  "from": "Rita Asturia",
                  "time ToLifeSec": 45
                }
                """;

        mockMvc.perform(post("/DevOps")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Hello Juan Perez your message will be send"));
    }

    @Test
    void shouldReturnErrorOnNonPostMethods() throws Exception {
        mockMvc.perform(get("/DevOps")).andExpect(status().isMethodNotAllowed()).andExpect(content().string("ERROR"));
        mockMvc.perform(put("/DevOps")).andExpect(status().isMethodNotAllowed()).andExpect(content().string("ERROR"));
        mockMvc.perform(delete("/DevOps")).andExpect(status().isMethodNotAllowed()).andExpect(content().string("ERROR"));
        mockMvc.perform(patch("/DevOps")).andExpect(status().isMethodNotAllowed()).andExpect(content().string("ERROR"));
    }

    @Test
    void shouldReturnErrorOnInvalidPayload() throws Exception {
        String invalidPayload = """
                {
                  "message": "",
                  "to": "Juan Perez"
                }
                """;

        mockMvc.perform(post("/DevOps")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("ERROR"));
    }
}