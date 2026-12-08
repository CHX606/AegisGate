package com.aegisgate.trade.management.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.aegisgate.trade.account.TenantMapper;
import com.aegisgate.trade.http.ApiAuthenticationFilter;
import com.aegisgate.trade.http.ApiExceptionHandler;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

class AdminSessionTest {
  private static AdminPasswords passwords;
  private static String hash;
  private MockMvc mvc;
  private AdminLoginLimiter limiter;
  private AdminUserMapper users;

  @BeforeAll
  static void passwords() {
    passwords = new AdminPasswords();
    hash = passwords.hash("correct-password");
  }

  @BeforeEach
  void setup() {
    users = mock(AdminUserMapper.class);
    when(users.owner()).thenReturn(new AdminUser(1, "owner", hash, null));
    limiter = mock(AdminLoginLimiter.class);
    AdminIdentity identity = new AdminIdentity("test-admin-token", users);
    AdminLogin login = new AdminLogin(users, passwords, limiter);
    mvc =
        MockMvcBuilders.standaloneSetup(new SessionController(login), new Mutation())
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new ApiAuthenticationFilter(mock(TenantMapper.class), identity))
            .build();
  }

  @Test
  void loginRotatesSessionAndRequiresCsrfForMutations() throws Exception {
    MockHttpSession previous = new MockHttpSession();
    var result =
        mvc.perform(
                post("/api/admin/session")
                    .session(previous)
                    .contentType("application/json")
                    .content(credentials(" OWNER ", "correct-password")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.authenticated").value(true))
            .andExpect(jsonPath("$.username").value("owner"))
            .andReturn();
    assertThat(previous.isInvalid()).isTrue();
    MockHttpSession current = (MockHttpSession) result.getRequest().getSession(false);
    assertThat(current.getAttribute(AdminIdentity.USER_ID)).isEqualTo(1);
    String csrf = (String) current.getAttribute(AdminIdentity.CSRF);
    mvc.perform(get("/api/admin/session").session(current))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("owner"));
    mvc.perform(post("/api/admin/mutate").session(current)).andExpect(status().isForbidden());
    mvc.perform(post("/api/admin/mutate").session(current).header("X-CSRF-Token", csrf))
        .andExpect(status().isOk());
    mvc.perform(delete("/api/admin/session").session(current).header("X-CSRF-Token", csrf))
        .andExpect(status().isOk());
    assertThat(current.isInvalid()).isTrue();
    verify(limiter).succeeded("127.0.0.1", "OWNER");
  }

  @Test
  void loginPreservesTheStoredDisplayCaseInTheSession() throws Exception {
    when(users.owner()).thenReturn(new AdminUser(1, "Mixed.Owner", hash, null));
    var result =
        mvc.perform(
                post("/api/admin/session")
                    .contentType("application/json")
                    .content(credentials("mixed.owner", "correct-password")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("Mixed.Owner"))
            .andReturn();
    MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
    mvc.perform(get("/api/admin/session").session(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("Mixed.Owner"));
  }

  @Test
  void passwordComparisonRemainsCaseSensitive() throws Exception {
    mvc.perform(
            post("/api/admin/session")
                .contentType("application/json")
                .content(credentials("OWNER", "CORRECT-PASSWORD")))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/admin/session")
                .contentType("application/json")
                .content(credentials("OWNER", "correct-password")))
        .andExpect(status().isOk());
    verify(limiter).failed("127.0.0.1", "OWNER");
  }

  @Test
  void adminHeadersStillWorkButOldBooleanSessionsDoNot() throws Exception {
    mvc.perform(post("/api/admin/mutate")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/admin/mutate").header("X-Admin-Token", "test-admin-token"))
        .andExpect(status().isOk());
    MockHttpSession previous = new MockHttpSession();
    previous.setAttribute("ag.admin", true);
    mvc.perform(get("/api/admin/session").session(previous)).andExpect(status().isUnauthorized());
  }

  @Test
  void incorrectUsernameAndPasswordReturnTheSameErrorWithoutSession() throws Exception {
    var wrongPassword =
        mvc.perform(
                post("/api/admin/session")
                    .contentType("application/json")
                    .content(credentials("owner", "wrong-password")))
            .andExpect(status().isUnauthorized())
            .andReturn();
    var unknownUser =
        mvc.perform(
                post("/api/admin/session")
                    .contentType("application/json")
                    .content(credentials("missing", "correct-password")))
            .andExpect(status().isUnauthorized())
            .andReturn();
    assertThat(wrongPassword.getResponse().getContentAsString())
        .isEqualTo(unknownUser.getResponse().getContentAsString());
    assertThat(wrongPassword.getRequest().getSession(false)).isNull();
    assertThat(unknownUser.getRequest().getSession(false)).isNull();
    verify(limiter).failed("127.0.0.1", "owner");
    verify(limiter).failed("127.0.0.1", "missing");
  }

  @Test
  void tokenIsNotABrowserPasswordAndThrottledLoginCreatesNoSession() throws Exception {
    mvc.perform(
            post("/api/admin/session")
                .contentType("application/json")
                .content("{\"token\":\"test-admin-token\"}"))
        .andExpect(status().isUnauthorized());
    doThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts"))
        .when(limiter)
        .check("127.0.0.1", "owner");
    var result =
        mvc.perform(
                post("/api/admin/session")
                    .contentType("application/json")
                    .content(credentials("owner", "correct-password")))
            .andExpect(status().isTooManyRequests())
            .andReturn();
    assertThat(result.getRequest().getSession(false)).isNull();
  }

  private String credentials(String username, String password) {
    return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
  }

  @RestController
  static class Mutation {
    @PostMapping("/api/admin/mutate")
    Map<String, Boolean> mutate() {
      return Map.of("ok", true);
    }
  }
}
