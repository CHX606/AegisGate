package com.aegisgate.trade.management.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AdminIdentity {
  public static final String USER_ID = "ag.admin.id";
  public static final String USERNAME = "ag.admin.username";
  public static final String CSRF = "ag.csrf";
  private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS");
  private final byte[] token;
  private final AdminUserMapper users;

  public AdminIdentity(@Value("${aegisgate.admin-token}") String token, AdminUserMapper users) {
    if (token.length() < 8) throw new IllegalArgumentException("ADMIN_TOKEN requires 8 characters");
    this.token = token.getBytes(StandardCharsets.UTF_8);
    this.users = users;
  }

  public boolean matches(String supplied) {
    return supplied != null
        && MessageDigest.isEqual(token, supplied.getBytes(StandardCharsets.UTF_8));
  }

  public boolean authenticated(HttpServletRequest request) {
    String supplied = request.getHeader("X-Admin-Token");
    if (supplied != null) return matches(supplied);
    HttpSession session = request.getSession(false);
    if (session == null || !Integer.valueOf(1).equals(session.getAttribute(USER_ID))) return false;
    AdminUser owner = users.owner();
    return owner != null && owner.username().equals(session.getAttribute(USERNAME));
  }

  public boolean csrfValid(HttpServletRequest request) {
    if (SAFE.contains(request.getMethod()) || matches(request.getHeader("X-Admin-Token")))
      return true;
    HttpSession session = request.getSession(false);
    String supplied = request.getHeader("X-CSRF-Token");
    if (session == null || supplied == null) return false;
    Object expected = session.getAttribute(CSRF);
    return expected instanceof String value
        && MessageDigest.isEqual(
            value.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
  }
}
