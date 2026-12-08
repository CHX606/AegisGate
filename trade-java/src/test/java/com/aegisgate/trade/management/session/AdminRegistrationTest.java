package com.aegisgate.trade.management.session;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.aegisgate.trade.account.TenantMapper;
import com.aegisgate.trade.http.ApiAuthenticationFilter;
import com.aegisgate.trade.http.ApiExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class AdminRegistrationTest {
  private static AdminPasswords passwords;
  private AdminUserMapper users;
  private AtomicReference<AdminUser> owner;
  private AdminRegistration registration;
  private MockMvc mvc;

  @BeforeAll
  static void passwords() {
    passwords = new AdminPasswords();
  }

  @BeforeEach
  void setup() {
    owner = new AtomicReference<>();
    users = mock(AdminUserMapper.class);
    when(users.owner()).thenAnswer(ignored -> owner.get());
    when(users.create(anyString(), anyString()))
        .thenAnswer(
            call -> {
              if (!owner.compareAndSet(
                  null, new AdminUser(1, call.getArgument(0), call.getArgument(1), null)))
                throw new DuplicateKeyException("singleton owner constraint");
              return 1;
            });
    registration = new AdminRegistration(users, passwords);
    AdminIdentity identity = new AdminIdentity("test-admin-token", users);
    mvc =
        MockMvcBuilders.standaloneSetup(new RegistrationController(registration))
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new ApiAuthenticationFilter(mock(TenantMapper.class), identity))
            .build();
  }

  @Test
  void firstRegistrationClosesPublicRegistrationWithoutLoggingIn() throws Exception {
    mvc.perform(get("/api/admin/setup"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.registrationOpen").value(true));
    String request = "{\"username\":\" First.Owner \",\"password\":\"secure-password\"}";
    var result =
        mvc.perform(post("/api/admin/register").contentType("application/json").content(request))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.registered").value(true))
            .andExpect(jsonPath("$.username").value("First.Owner"))
            .andReturn();
    assertThat(result.getRequest().getSession(false)).isNull();
    assertThat(result.getResponse().getContentAsString())
        .doesNotContain("secure-password", "passwordHash");
    assertThat(owner.get().passwordHash()).startsWith("$2a$12$").isNotEqualTo("secure-password");
    assertThat(owner.get().username()).isEqualTo("First.Owner");
    assertThat(passwords.matches("secure-password", owner.get().passwordHash())).isTrue();
    mvc.perform(get("/api/admin/setup")).andExpect(jsonPath("$.registrationOpen").value(false));
    mvc.perform(post("/api/admin/register").contentType("application/json").content(request))
        .andExpect(status().isForbidden());
    verify(users, times(1)).create(anyString(), anyString());
  }

  @Test
  void databaseSingletonRaceIsReportedAsClosedRegistration() {
    doThrow(new DuplicateKeyException("id 1 already exists"))
        .when(users)
        .create(anyString(), anyString());
    assertThatThrownBy(
            () -> registration.register(new AdminCredentials("owner", "secure-password")))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
  }

  @Test
  void passwordAndHashAreNotExposedBySerializationOrToString() throws Exception {
    String hash = passwords.hash("private-password");
    AdminUser user = new AdminUser(1, "owner", hash, null);
    assertThat(new ObjectMapper().writeValueAsString(user)).doesNotContain(hash, "passwordHash");
    assertThat(user.toString()).doesNotContain(hash);
    AdminCredentials input = new AdminCredentials("owner", "private-password");
    assertThat(new ObjectMapper().writeValueAsString(input)).doesNotContain("private-password");
    assertThat(input.toString()).doesNotContain("private-password");
  }

  @Test
  void registrationValidatesAsciiUsernameAndUtf8PasswordBytes() throws Exception {
    mvc.perform(
            post("/api/admin/register")
                .contentType("application/json")
                .content("{\"username\":\"管理员\",\"password\":\"secure-password\"}"))
        .andExpect(status().isBadRequest());
    assertThat(AdminPasswords.acceptable("a".repeat(7))).isFalse();
    assertThat(AdminPasswords.acceptable("密".repeat(24))).isTrue();
    assertThat(AdminPasswords.acceptable("密".repeat(25))).isFalse();
    assertThat(AdminPasswords.acceptable(" ".repeat(8))).isFalse();
    assertThat(new AdminCredentials(" OWNER-1 ", "unused").normalizedUsername())
        .isEqualTo("OWNER-1");
    verify(users, never()).create(anyString(), anyString());
  }
}
