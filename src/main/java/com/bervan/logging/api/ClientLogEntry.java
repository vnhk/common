package com.bervan.logging.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ClientLogEntry {
    @NotBlank @Pattern(regexp = "DEBUG|ERROR|WARN")
    private String level;
    @NotBlank @Size(max = 3000)
    private String message;
    @NotBlank @Size(max = 80)
    private String source;
    @Size(max = 500)
    private String route;
    @Size(max = 500)
    private String userAgent;
    @Size(max = 80)
    private String deviceId;
    @Size(max = 40)
    private String occurredAt;
}
