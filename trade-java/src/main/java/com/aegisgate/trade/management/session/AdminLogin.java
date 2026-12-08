package com.aegisgate.trade.management.session;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminLogin {
  private final AdminUserMapper users;
  private final AdminPasswords passwords;
  private final AdminLoginLimiter limiter;

  public AdminLogin(AdminUserMapper users, AdminPasswords passwords, AdminLoginLimiter limiter) {
    this.users = users;
    this.passwords = passwords;
    this.limiter = limiter;
  }

  public AdminUser authenticate(AdminCredentials credentials, String peer) {
    String username = credentials.loginName();
    limiter.check(peer, username);
    AdminUser owner = users.owner();
    boolean passwordMatches =
        passwords.matches(credentials.password(), owner == null ? null : owner.passwordHash());
    if (!passwordMatches || owner == null || !owner.username().equalsIgnoreCase(username)) {
      limiter.failed(peer, username);
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Incorrect username or password");
    }
    limiter.succeeded(peer, username);
    return owner;
  }
}
