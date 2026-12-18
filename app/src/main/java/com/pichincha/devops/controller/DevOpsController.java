package com.pichincha.devops.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.support.WebExchangeBindException;

import com.pichincha.devops.dto.DevOpsRequest;
import com.pichincha.devops.dto.DevOpsResponse;
import com.pichincha.devops.service.MessageDispatchService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/DevOps")
public class DevOpsController {

    private final MessageDispatchService messageDispatchService;

    public DevOpsController(MessageDispatchService messageDispatchService) {
        this.messageDispatchService = messageDispatchService;
    }

    @RequestMapping(method = RequestMethod.POST, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<DevOpsResponse> handlePost(@Valid @RequestBody DevOpsRequest request) {
        return ResponseEntity.ok(messageDispatchService.dispatch(request));
    }

    @RequestMapping(method = {
            RequestMethod.GET,
            RequestMethod.PUT,
            RequestMethod.DELETE,
            RequestMethod.PATCH,
            RequestMethod.HEAD,
            RequestMethod.OPTIONS
    })
    public ResponseEntity<String> handleUnsupportedMethods() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .contentType(MediaType.TEXT_PLAIN)
                .body("ERROR");
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, WebExchangeBindException.class})
    public ResponseEntity<String> handleValidationError() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.TEXT_PLAIN)
                .body("ERROR");
    }
}