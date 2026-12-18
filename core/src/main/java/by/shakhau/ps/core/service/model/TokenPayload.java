package by.shakhau.ps.core.service.model;

import java.util.List;
import java.util.UUID;

public record TokenPayload(
            UUID userId,
            UUID sessionId,
            List<String> roles
    ) {}