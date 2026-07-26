package com.example.notif.common;

/**
 * The delivery channels the service supports.
 *
 * <p>{@code IN_APP} differs from the others: it has no external provider, and delivery means persisting
 * a message the recipient later pulls from their inbox.
 */
public enum Channel {
    EMAIL,
    SMS,
    PUSH,
    IN_APP
}
