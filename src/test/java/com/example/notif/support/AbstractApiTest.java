package com.example.notif.support;

import com.example.notif.tenant.ApiKeyRole;
import com.example.notif.tenant.ApiKeyService;
import com.example.notif.tenant.TenantService;
import com.example.notif.tenant.dto.CreateTenantRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Base class for HTTP-level tests: full context, real Postgres, MockMvc through the security filter
 * chain so authentication and authorization are genuinely exercised.
 */
@AutoConfigureMockMvc
public abstract class AbstractApiTest extends AbstractIntegrationTest {

    protected static final String API_KEY_HEADER = "X-API-Key";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected TenantService tenantService;

    @Autowired
    protected ApiKeyService apiKeyService;

    /** Creates a tenant with a unique slug and returns its details plus a usable API key. */
    protected TestTenant createTenant(String slugPrefix) {
        String slug = slugPrefix + "-" + Long.toHexString(System.nanoTime());
        TenantService.NewTenant created = tenantService.create(
                new CreateTenantRequest("Tenant " + slug, slug, 100, 200, "en-US"));
        return new TestTenant(created.tenant().getId(), slug, created.apiKeyPlaintext());
    }

    /** Issues a fresh platform-admin key. */
    protected String platformApiKey() {
        return apiKeyService.issue(null, ApiKeyRole.PLATFORM_ADMIN, "test platform key").plaintext();
    }

    protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder builder, String apiKey) {
        return builder.header(API_KEY_HEADER, apiKey);
    }

    protected MockHttpServletRequestBuilder getAuthed(String url, String apiKey) {
        return get(url).header(API_KEY_HEADER, apiKey);
    }

    protected String json(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    public record TestTenant(java.util.UUID id, String slug, String apiKey) {
    }
}
