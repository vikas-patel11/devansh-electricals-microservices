package com.devanshelectricals.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "devansh.gateway")
@Data
public class DevanshGatewayProperties {

    /** Ant-style patterns that never require a token. */
    private List<String> publicPaths = List.of();

    /** Ant-style patterns that require ROLE_ADMIN on top of a valid token. */
    private List<String> adminPaths = List.of();
}
