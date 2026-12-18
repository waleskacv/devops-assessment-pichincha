package com.pichincha.devops.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DevOpsRequest(
        @NotBlank String message,
        @NotBlank String to,
        @NotBlank String from,
        @NotNull @Positive @JsonProperty("time ToLifeSec") Integer timeToLifeSec
) {
}