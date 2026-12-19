package com.pichincha.devops.service;

import com.pichincha.devops.dto.DevOpsRequest;
import com.pichincha.devops.dto.DevOpsResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MessageDispatchServiceTest {

    private final MessageDispatchService service = new MessageDispatchService();

    @Test
    void shouldReturnExpectedMessageFormat() {
        DevOpsRequest request = new DevOpsRequest("This is a test", "Juan Perez", "Rita Asturia", 45);

        DevOpsResponse response = service.dispatch(request);

        assertEquals("Hello Juan Perez your message will be send", response.message());
    }
}