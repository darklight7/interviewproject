package com.example.notif.template;

public enum TemplateVersionStatus {
    /** Editable, not yet resolvable by a send. */
    DRAFT,
    /** Immutable and live: this is what sends render from. */
    PUBLISHED,
    /** Superseded by a later publish; retained so historical deliveries stay explainable. */
    ARCHIVED
}
