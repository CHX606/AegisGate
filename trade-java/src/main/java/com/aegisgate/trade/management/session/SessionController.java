package com.aegisgate.trade.management.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/session")
public class SessionController {
  private final AdminLogin login;

  public SessionController(AdminLogin login) {
    this.login = login;
  }

  @PostMapping
  public SessionView login(@RequestBody AdminCredentials body, HttpServletRequest request) {
    AdminUser user = login.authenticate(body, request.getRemoteAddr());
    HttpSession previous = request.getSession(false);
    if (previous != null) previous.invalidate();
    HttpSession session = request.getSession(true);
    session.setAttribute(AdminIdentity.USER_ID, user.id());
    session.setAttribute(AdminIdentity.USERNAME, user.username());
    session.setAttribute(AdminIdentity.CSRF, UUID.randomUUID().toString());
    return view(session);
  }

  @GetMapping
  public SessionView current(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session == null)
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    return view(session);
  }

  @DeleteMapping
  public void logout(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session != null) session.invalidate();
  }

  private SessionView view(HttpSession session) {
    return new SessionView(
        true,
        (String) session.getAttribute(AdminIdentity.CSRF),
        (String) session.getAttribute(AdminIdentity.USERNAME));
  }

  public record SessionView(boolean authenticated, String csrfToken, String username) {}
}
