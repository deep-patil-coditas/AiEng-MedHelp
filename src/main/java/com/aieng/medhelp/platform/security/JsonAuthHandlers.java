package com.aieng.medhelp.platform.security;

import java.io.IOException;

import com.aieng.medhelp.platform.web.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** JSON 401 (with {@code WWW-Authenticate: Basic}) and 403 bodies (PLAT-S02, PLAT-S03, PLAT-S60). */
@Component
class JsonAuthHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    static final String REALM = "medhelp";

    private final ObjectMapper json;

    JsonAuthHandlers(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"" + REALM + "\"");
        write(response, HttpServletResponse.SC_UNAUTHORIZED,
                new ApiError("UNAUTHORIZED", "Authentication is required."));
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e)
            throws IOException {
        write(response, HttpServletResponse.SC_FORBIDDEN,
                new ApiError("FORBIDDEN", "Your role is not allowed to do this."));
    }

    private void write(HttpServletResponse response, int status, ApiError body) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), body);
    }
}
