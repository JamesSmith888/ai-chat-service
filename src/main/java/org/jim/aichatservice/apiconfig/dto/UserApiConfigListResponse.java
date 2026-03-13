package org.jim.aichatservice.apiconfig.dto;

import java.util.List;

public record UserApiConfigListResponse(
        List<UserApiConfigResponse> configs
) {}
