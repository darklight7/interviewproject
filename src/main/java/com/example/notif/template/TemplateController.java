package com.example.notif.template;

import java.util.List;

import com.example.notif.common.Channel;
import com.example.notif.security.CurrentTenant;
import com.example.notif.template.dto.CreateTemplateRequest;
import com.example.notif.template.dto.CreateVersionRequest;
import com.example.notif.template.dto.PreviewRequest;
import com.example.notif.template.dto.PreviewResponse;
import com.example.notif.template.dto.TemplateResponse;
import com.example.notif.template.dto.TemplateWithVersionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Template authoring.
 *
 * <p>A template is identified by (key, channel, locale), so the routes below take {@code channel} and
 * {@code locale} as query parameters alongside the key in the path.
 */
@RestController
@RequestMapping("/api/v1/templates")
@PreAuthorize("hasRole('TENANT_ADMIN')")
@Tag(name = "Templates", description = "Versioned tenant templates with variable substitution")
public class TemplateController {

    private final TemplateService templateService;
    private final CurrentTenant currentTenant;

    public TemplateController(TemplateService templateService, CurrentTenant currentTenant) {
        this.templateService = templateService;
        this.currentTenant = currentTenant;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a template and its first draft version",
            description = "requiredVars may be omitted, in which case it is derived from the "
                    + "placeholders found in the subject and body.")
    public TemplateWithVersionResponse create(@Valid @RequestBody CreateTemplateRequest request) {
        return TemplateWithVersionResponse.from(templateService.create(currentTenant.id(), request));
    }

    @GetMapping
    @Operation(summary = "List templates, optionally filtered by key or channel")
    public List<TemplateResponse> list(@RequestParam(required = false) String key,
                                       @RequestParam(required = false) Channel channel) {
        return templateService.list(currentTenant.id(), key, channel).stream()
                .map(TemplateResponse::from)
                .toList();
    }

    @GetMapping("/{key}")
    @Operation(summary = "Get every channel, locale and version for a template key")
    public List<TemplateResponse> getByKey(@PathVariable String key) {
        return templateService.getByKey(currentTenant.id(), key).stream()
                .map(TemplateResponse::withVersions)
                .toList();
    }

    @PostMapping("/{key}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a new draft version",
            description = "Published versions are immutable, so every edit creates a new draft.")
    public TemplateWithVersionResponse addVersion(@PathVariable String key,
                                                  @RequestParam Channel channel,
                                                  @RequestParam(required = false) String locale,
                                                  @Valid @RequestBody CreateVersionRequest request) {
        return TemplateWithVersionResponse.from(
                templateService.addVersion(currentTenant.id(), key, channel, locale, request));
    }

    @PostMapping("/{key}/versions/{version}/publish")
    @Operation(summary = "Publish a draft version",
            description = "The previously published version is archived, not deleted, so historical "
                    + "deliveries remain explainable.")
    public TemplateWithVersionResponse publish(@PathVariable String key,
                                               @PathVariable int version,
                                               @RequestParam Channel channel,
                                               @RequestParam(required = false) String locale) {
        return TemplateWithVersionResponse.from(
                templateService.publish(currentTenant.id(), key, channel, locale, version));
    }

    @PostMapping("/{key}/preview")
    @Operation(summary = "Render a template without sending",
            description = "Defaults to the published version; pass version to preview a specific one.")
    public PreviewResponse preview(@PathVariable String key,
                                   @RequestParam Channel channel,
                                   @RequestParam(required = false) String locale,
                                   @RequestParam(required = false) Integer version,
                                   @RequestBody(required = false) PreviewRequest request) {
        return PreviewResponse.from(templateService.preview(currentTenant.id(), key, channel, locale,
                version, request == null ? null : request.variables()));
    }

    @DeleteMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a template and all of its versions")
    public void delete(@PathVariable String key,
                       @RequestParam Channel channel,
                       @RequestParam(required = false) String locale) {
        templateService.delete(currentTenant.id(), key, channel, locale);
    }
}
