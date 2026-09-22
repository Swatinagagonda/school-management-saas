package com.schoolmanagement.communication.dto;

/**
 * The badge on the bell (NOT-3).
 *
 * <p>Its own endpoint rather than a field on the inbox: the badge is polled on
 * every page and must not drag a page of notifications along with it. Backed
 * by the partial index on unread rows.
 */
public record UnreadCountResponse(long unread) {
}
