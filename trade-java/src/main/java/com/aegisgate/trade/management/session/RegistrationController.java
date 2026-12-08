package com.aegisgate.trade.management.session;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class RegistrationController {
  private final AdminRegistration registration;

  public RegistrationController(AdminRegistration registration) {
    this.registration = registration;
  }

  @GetMapping("/setup")
  public Setup setup() {
    return new Setup(registration.open());
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public Registered register(@RequestBody AdminCredentials body) {
    return new Registered(true, registration.register(body));
  }

  public record Setup(boolean registrationOpen) {}

  public record Registered(boolean registered, String username) {}
}
