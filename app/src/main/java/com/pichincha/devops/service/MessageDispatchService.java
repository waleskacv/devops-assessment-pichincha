package com.pichincha.devops.service;

import org.springframework.stereotype.Service;

import com.pichincha.devops.dto.DevOpsRequest;
import com.pichincha.devops.dto.DevOpsResponse;

@Service
public class MessageDispatchService {

    public DevOpsResponse dispatch(DevOpsRequest request) {
        String formattedMessage = "Hello " + request.to() + " your message will be send";
        return new DevOpsResponse(formattedMessage);
    }
}