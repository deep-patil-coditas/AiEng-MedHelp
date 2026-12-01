package com.aieng.medhelp.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Path;

import com.aieng.medhelp.platform.support.Apps;
import com.aieng.medhelp.platform.support.PlatformTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

@PlatformTest
class SecurityTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    UserDetailsService users;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("PLAT-T01 startup fails with a clear message when a user password env var is missing")
    void missingPasswordFailsStartup(@TempDir Path dir) {
        Throwable noDoctor = catchThrowable(() -> Apps.start(dir.resolve("a.json"), "MEDHELP_DOCTOR_PASSWORD=").close());
        assertThat(noDoctor).as("startup without doctor password").isNotNull();
        assertThat(NestedExceptionUtils.getMostSpecificCause(noDoctor).getMessage())
                .contains("MEDHELP_DOCTOR_PASSWORD is not set");

        Throwable noAdmin = catchThrowable(() -> Apps.start(dir.resolve("b.json"), "MEDHELP_ADMIN_PASSWORD=").close());
        assertThat(noAdmin).as("startup without admin password").isNotNull();
        assertThat(NestedExceptionUtils.getMostSpecificCause(noAdmin).getMessage())
                .contains("MEDHELP_ADMIN_PASSWORD is not set");
    }

    @Test
    @DisplayName("PLAT-T02 doctor and admin exist in memory with BCrypt passwords and their roles; no users table")
    void seededUsers() {
        UserDetails doctor = users.loadUserByUsername("doctor");
        UserDetails admin = users.loadUserByUsername("admin");

        assertThat(doctor.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_DOCTOR");
        assertThat(admin.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_ADMIN");
        assertThat(doctor.getPassword()).startsWith("$2").isNotEqualTo("doctor-pass");
        assertThat(admin.getPassword()).startsWith("$2").isNotEqualTo("admin-pass");

        Integer userTables = jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME LIKE '%USER%'""", Integer.class);
        assertThat(userTables).isZero();
    }

    @Test
    @DisplayName("PLAT-T03 missing or wrong credentials give 401 UNAUTHORIZED JSON with WWW-Authenticate: Basic")
    void unauthorized() throws Exception {
        mvc.perform(get("/api/documents"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.startsWith("Basic")))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isNotEmpty());

        mvc.perform(get("/api/documents").with(httpBasic("doctor", "wrong")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.startsWith("Basic")))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("PLAT-T06 routes owned by other modules are reachable for their roles (not 401/403)")
    void otherModuleRoutesSecured() throws Exception {
        int metrics = mvc.perform(get("/api/metrics/usage").with(httpBasic("admin", "admin-pass")))
                .andReturn().getResponse().getStatus();
        int diagnosis = mvc.perform(post("/api/diagnosis/sessions").with(httpBasic("doctor", "doctor-pass"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"symptoms\":\"fever\"}"))
                .andReturn().getResponse().getStatus();

        assertThat(metrics).isNotIn(401, 403);
        assertThat(diagnosis).isNotIn(401, 403);
    }
}
