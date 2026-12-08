package com.aegisgate.trade.management.session;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminRegistration {
  private final AdminUserMapper users;
  private final AdminPasswords passwords;

  public AdminRegistration(AdminUserMapper users, AdminPasswords passwords) {
    this.users = users;
    this.passwords = passwords;
  }

  public boolean open() {
    return users.owner() == null;
  }

  @Transactional
  public String register(AdminCredentials credentials) {
    if (!open()) throw closed();
    String username = credentials.normalizedUsername();
    String hash = passwords.hash(credentials.password());
    try {
      users.create(username, hash);
      return username;
    } catch (DuplicateKeyException exception) {
      throw closed();
    }
  }

  private ResponseStatusException closed() {
    return new ResponseStatusException(
        HttpStatus.FORBIDDEN, "Administrator registration is closed");
  }
}
