package com.example.notif.template;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.example.notif.common.ApiException;
import com.example.notif.common.Channel;
import com.example.notif.template.dto.CreateTemplateRequest;
import com.example.notif.template.dto.CreateVersionRequest;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TemplateService {

    private final TemplateRepository templateRepository;
    private final TemplateVersionRepository versionRepository;
    private final TemplateRenderer renderer;
    private final Clock clock;

    public TemplateService(TemplateRepository templateRepository,
                           TemplateVersionRepository versionRepository,
                           TemplateRenderer renderer,
                           Clock clock) {
        this.templateRepository = templateRepository;
        this.versionRepository = versionRepository;
        this.renderer = renderer;
        this.clock = clock;
    }

    /** Creates a template and its first draft version. */
    @Transactional
    public TemplateWithVersion create(UUID tenantId, CreateTemplateRequest request) {
        String locale = normaliseLocale(request.locale());

        templateRepository
                .findByTenantIdAndKeyAndChannelAndLocale(tenantId, request.key(), request.channel(), locale)
                .ifPresent(existing -> {
                    throw new ApiException.ConflictException(
                            ("Template '%s' already exists for channel %s and locale %s; "
                                    + "POST a new version instead")
                                    .formatted(request.key(), request.channel(), locale));
                });

        requireSubjectRules(request.channel(), request.subject());

        Instant now = clock.instant();
        Template template = new Template(UUID.randomUUID(), tenantId, request.key(), request.channel(),
                locale, now);
        templateRepository.save(template);

        TemplateVersion version = buildVersion(template, 1, request.subject(), request.body(),
                request.requiredVars(), now);
        versionRepository.save(version);

        return new TemplateWithVersion(template, version);
    }

    /** Adds a new draft version. Published versions are immutable, so edits always land here. */
    @Transactional
    public TemplateWithVersion addVersion(UUID tenantId, String key, Channel channel, String locale,
                                          CreateVersionRequest request) {
        Template template = requireTemplate(tenantId, key, channel, normaliseLocale(locale));
        requireSubjectRules(channel, request.subject());

        int nextVersion = versionRepository.findTopByTemplateIdOrderByVersionDesc(template.getId())
                .map(v -> v.getVersion() + 1)
                .orElse(1);

        Instant now = clock.instant();
        TemplateVersion version = buildVersion(template, nextVersion, request.subject(), request.body(),
                request.requiredVars(), now);
        versionRepository.save(version);
        template.touch(now);

        return new TemplateWithVersion(template, version);
    }

    /**
     * Publishes a draft: it becomes the version sends resolve to, and the previously published version
     * is archived rather than deleted so historical deliveries stay explainable.
     */
    @Transactional
    public TemplateWithVersion publish(UUID tenantId, String key, Channel channel, String locale,
                                       int versionNumber) {
        Template template = requireTemplate(tenantId, key, channel, normaliseLocale(locale));

        TemplateVersion version = versionRepository
                .findByTemplateIdAndVersion(template.getId(), versionNumber)
                .orElseThrow(() -> ApiException.NotFoundException.of("Template version", versionNumber));

        if (version.isPublished()) {
            throw new ApiException.ConflictException(
                    "Version %d is already published".formatted(versionNumber));
        }
        if (!version.isDraft()) {
            throw new ApiException.ConflictException(
                    "Version %d is archived and cannot be republished; create a new version"
                            .formatted(versionNumber));
        }

        Instant now = clock.instant();
        if (template.getCurrentVersionId() != null) {
            versionRepository.findById(template.getCurrentVersionId())
                    .ifPresent(TemplateVersion::archive);
        }

        version.publish(now);
        template.setCurrentVersionId(version.getId());
        template.touch(now);

        return new TemplateWithVersion(template, version);
    }

    @Transactional(readOnly = true)
    public List<Template> list(UUID tenantId, String key, Channel channel) {
        if (key != null) {
            return templateRepository.findByTenantIdAndKeyOrderByChannelAscLocaleAsc(tenantId, key);
        }
        if (channel != null) {
            return templateRepository.findByTenantIdAndChannelOrderByKeyAsc(tenantId, channel);
        }
        return templateRepository.findByTenantIdOrderByKeyAscChannelAsc(tenantId);
    }

    @Transactional(readOnly = true)
    public List<TemplateWithVersions> getByKey(UUID tenantId, String key) {
        List<Template> templates =
                templateRepository.findByTenantIdAndKeyOrderByChannelAscLocaleAsc(tenantId, key);
        if (templates.isEmpty()) {
            throw ApiException.NotFoundException.of("Template", key);
        }
        return templates.stream()
                .map(t -> new TemplateWithVersions(
                        t, versionRepository.findByTemplateIdOrderByVersionDesc(t.getId())))
                .toList();
    }

    @Transactional
    public void delete(UUID tenantId, String key, Channel channel, String locale) {
        Template template = requireTemplate(tenantId, key, channel, normaliseLocale(locale));
        // Break the FK from template to its current version before removing the versions.
        template.setCurrentVersionId(null);
        versionRepository.deleteAll(versionRepository.findByTemplateIdOrderByVersionDesc(template.getId()));
        templateRepository.delete(template);
    }

    /**
     * Resolves the published version a send should render, preferring the recipient's locale.
     *
     * <p>Fallback chain: exact locale, then the tenant's default locale, then any published version for
     * that key and channel. A tenant that never localises anything simply always hits the last step.
     */
    @Transactional(readOnly = true)
    public Optional<ResolvedTemplate> resolveForSend(UUID tenantId, String key, Channel channel,
                                                     String recipientLocale, String tenantDefaultLocale) {
        List<String> candidates = new ArrayList<>();
        if (recipientLocale != null) {
            candidates.add(normaliseLocale(recipientLocale));
        }
        if (tenantDefaultLocale != null) {
            candidates.add(normaliseLocale(tenantDefaultLocale));
        }

        for (String locale : candidates) {
            Optional<ResolvedTemplate> match =
                    templateRepository.findByTenantIdAndKeyAndChannelAndLocale(tenantId, key, channel, locale)
                            .flatMap(this::toPublished);
            if (match.isPresent()) {
                return match;
            }
        }

        // Any published version for this key+channel, deterministically ordered so the same send always
        // resolves the same way.
        return templateRepository.findByTenantIdAndKeyAndChannel(tenantId, key, channel).stream()
                .sorted(Comparator.comparing(Template::getLocale))
                .map(this::toPublished)
                .flatMap(Optional::stream)
                .findFirst();
    }

    /** Renders without sending, reporting variables that were supplied but never used. */
    @Transactional(readOnly = true)
    public PreviewResult preview(UUID tenantId, String key, Channel channel, String locale,
                                 Integer versionNumber, Map<String, String> variables) {
        Template template = requireTemplate(tenantId, key, channel, normaliseLocale(locale));

        TemplateVersion version;
        if (versionNumber != null) {
            version = versionRepository.findByTemplateIdAndVersion(template.getId(), versionNumber)
                    .orElseThrow(() -> ApiException.NotFoundException.of(
                            "Template version", versionNumber));
        } else {
            version = template.getCurrentVersionId() != null
                    ? versionRepository.findById(template.getCurrentVersionId()).orElseThrow()
                    : versionRepository.findTopByTemplateIdOrderByVersionDesc(template.getId())
                            .orElseThrow(() -> ApiException.NotFoundException.of("Template version", key));
        }

        Map<String, String> supplied = variables == null ? Map.of() : variables;
        requireDeclaredVariables(version, supplied);

        String subject = renderer.render(version.getSubject(), supplied, channel);
        String body = renderer.render(version.getBody(), supplied, channel);

        Set<String> used = new LinkedHashSet<>(renderer.extractVariables(version.getBody()));
        used.addAll(renderer.extractVariables(version.getSubject()));

        List<String> unused = supplied.keySet().stream().filter(k -> !used.contains(k)).sorted().toList();

        return new PreviewResult(version, subject, body, unused);
    }

    /**
     * Renders a resolved version. Called by Phase 4 at enqueue time so a variable mistake fails the
     * request rather than surfacing later as a dead-lettered delivery.
     */
    public RenderedContent render(TemplateVersion version, Channel channel,
                                  Map<String, String> variables) {
        Map<String, String> supplied = variables == null ? Map.of() : variables;
        requireDeclaredVariables(version, supplied);
        return new RenderedContent(
                renderer.render(version.getSubject(), supplied, channel),
                renderer.render(version.getBody(), supplied, channel));
    }

    private Optional<ResolvedTemplate> toPublished(Template template) {
        if (template.getCurrentVersionId() == null) {
            return Optional.empty();
        }
        return versionRepository.findById(template.getCurrentVersionId())
                .map(version -> new ResolvedTemplate(template, version));
    }

    private void requireDeclaredVariables(TemplateVersion version, Map<String, String> supplied) {
        Set<String> missing = new LinkedHashSet<>();
        for (String required : version.getRequiredVars()) {
            if (!supplied.containsKey(required) || supplied.get(required) == null) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            throw TemplateVariableException.missing(missing);
        }
    }

    private TemplateVersion buildVersion(Template template, int versionNumber, String subject,
                                         String body, List<String> declaredVars, Instant now) {
        // Parsing here means a malformed placeholder is rejected at authoring time rather than at send.
        Set<String> found = new LinkedHashSet<>(renderer.extractVariables(body));
        found.addAll(renderer.extractVariables(subject));

        List<String> requiredVars;
        if (declaredVars == null || declaredVars.isEmpty()) {
            requiredVars = List.copyOf(found);
        } else {
            List<String> undeclared = declaredVars.stream().filter(v -> !found.contains(v)).toList();
            if (!undeclared.isEmpty()) {
                throw new ApiException.UnprocessableException(
                        "requiredVars declares variables absent from the template: %s"
                                .formatted(String.join(", ", undeclared)));
            }
            requiredVars = List.copyOf(declaredVars);
        }

        return new TemplateVersion(UUID.randomUUID(), template.getId(), template.getTenantId(),
                versionNumber, subject, body, requiredVars, now);
    }

    private Template requireTemplate(UUID tenantId, String key, Channel channel, String locale) {
        return templateRepository.findByTenantIdAndKeyAndChannelAndLocale(tenantId, key, channel, locale)
                .orElseThrow(() -> ApiException.NotFoundException.of(
                        "Template", "%s/%s/%s".formatted(key, channel, locale)));
    }

    /**
     * Email requires a subject line. SMS has no concept of one, so supplying it is a mistake worth
     * reporting rather than silently dropping. Push and in-app use it as the notification title.
     */
    private void requireSubjectRules(Channel channel, String subject) {
        boolean hasSubject = subject != null && !subject.isBlank();
        if (channel == Channel.EMAIL && !hasSubject) {
            throw new ApiException.UnprocessableException("subject is required for EMAIL templates");
        }
        if (channel == Channel.SMS && hasSubject) {
            throw new ApiException.UnprocessableException("SMS templates must not define a subject");
        }
    }

    private static String normaliseLocale(String locale) {
        return locale == null || locale.isBlank() ? "en-US" : locale.trim();
    }

    public record TemplateWithVersion(Template template, TemplateVersion version) {
    }

    public record TemplateWithVersions(Template template, List<TemplateVersion> versions) {
    }

    public record ResolvedTemplate(Template template, TemplateVersion version) {
    }

    public record RenderedContent(String subject, String body) {
    }

    public record PreviewResult(TemplateVersion version, String subject, String body,
                                List<String> unusedVariables) {
    }
}
