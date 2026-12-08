package com.aegisgate.trade.http;

import com.aegisgate.trade.account.TenantAccount;
import com.aegisgate.trade.account.TenantMapper;
import com.aegisgate.trade.management.session.AdminIdentity;
import com.aegisgate.trade.management.tenant.ApiKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

@Component
public class ApiAuthenticationFilter extends OncePerRequestFilter {
  private final TenantMapper tenants;
  private final AdminIdentity admin;

  public ApiAuthenticationFilter(TenantMapper tenants, AdminIdentity admin) {
    this.tenants = tenants;
    this.admin = admin;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !path(request).startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    response.setHeader("Cache-Control", "no-store");
    if (publicAuthRoute(request)) {
      chain.doFilter(request, response);
      return;
    }
    try {
      if (!allow(request, response)) return;
    } catch (DataAccessException exception) {
      logger.error("Tenant authentication database unavailable", exception);
      response.setStatus(503);
      response.setContentType("application/json");
      response.getWriter().write("{\"error\":\"Authentication service unavailable\"}");
      return;
    }
    chain.doFilter(request, response);
  }

  private boolean publicAuthRoute(HttpServletRequest request) {
    String path = path(request);
    String method = request.getMethod();
    return (method.equals("GET") && path.equals("/api/admin/setup"))
        || (method.equals("POST")
            && (path.equals("/api/admin/register") || path.equals("/api/admin/session")));
  }

  private boolean allow(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    if (!authorized(request)) {
      reject(response);
      return false;
    }
    if (path(request).startsWith("/api/admin/") && !admin.csrfValid(request)) {
      response.setStatus(403);
      response.setContentType("application/json");
      response.getWriter().write("{\"error\":\"Invalid CSRF token\"}");
      return false;
    }
    return true;
  }

  private boolean authorized(HttpServletRequest request) {
    return path(request).startsWith("/api/admin/")
        ? admin.authenticated(request)
        : authenticate(request);
  }

  private String path(HttpServletRequest request) {
    return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
  }

  private boolean authenticate(HttpServletRequest request) {
    String authorization = request.getHeader("Authorization");
    if (authorization == null || !authorization.startsWith("Bearer ")) return false;
    String key = authorization.substring(7);
    if (key.isBlank() || key.length() > 512) return false;
    TenantAccount tenant = tenants.findByHash(ApiKeys.hash(key));
    if (tenant == null || !tenant.enabled()) return false;
    request.setAttribute("tenant", tenant);
    return true;
  }

  private void reject(HttpServletResponse response) throws IOException {
    response.setStatus(401);
    response.setContentType("application/json");
    response.getWriter().write("{\"error\":\"Unauthorized\"}");
  }
}
