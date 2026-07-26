package com.example.notif.security;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import com.example.notif.common.TenantContext;
import com.example.notif.tenant.ApiKey;
import com.example.notif.tenant.ApiKeyRole;
import com.example.notif.tenant.ApiKeyService;
import com.example.notif.tenant.Tenant;
import com.example.notif.tenant.TenantRepository;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authenticates requests carrying an {@code X-API-Key} header.
 *
 * <p>Requests without the header pass through unauthenticated; the authorization rules in
 * {@link SecurityConfig} then reject them. This keeps public endpoints (health, OpenAPI) working without
 * special-casing them here.
 */
@Component
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";

    private final ApiKeyService apiKeyService;
    private final TenantRepository tenantRepository;

    public ApiKeyAuthFilter(ApiKeyService apiKeyService, TenantRepository tenantRepository) {
        this.apiKeyService = apiKeyService;
        this.tenantRepository = tenantRepository;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String presented = request.getHeader(HEADER);
        if (presented == null || presented.isBlank()) {
            chain.doFilter(request, response);
            return;
        }

        Optional<ApiKey> resolved = apiKeyService.authenticate(presented.trim());
        if (resolved.isEmpty()) {
            unauthorized(response, "Invalid or revoked API key");
            return;
        }

        ApiKey key = resolved.get();

        // A suspended tenant's keys stop working immediately, without having to revoke each one.
        if (key.getRole() == ApiKeyRole.TENANT_ADMIN) {
            Optional<Tenant> tenant = tenantRepository.findById(key.getTenantId());
            if (tenant.isEmpty() || !tenant.get().isActive()) {
                unauthorized(response, "Tenant is suspended or no longer exists");
                return;
            }
        }

        ApiKeyPrincipal principal = new ApiKeyPrincipal(
                key.getId(), key.getTenantId(), key.getRole(), key.getKeyPrefix());

        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority(key.getRole().authority())));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        if (principal.tenantId() != null) {
            TenantContext.set(principal.tenantId());
        }

        try {
            chain.doFilter(request, response);
        } finally {
            // Must always run: worker threads and pooled request threads must never inherit a tenant.
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private void unauthorized(HttpServletResponse response, String detail) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"type":"about:blank","title":"Unauthorized","status":401,"detail":"%s"}"""
                .formatted(detail));
    }
}
