package com.schoolmanagement.communication;

/**
 * Where a notice is in its life (NOT-2).
 *
 * <p>{@code DRAFT -> PUBLISHED -> ARCHIVED}, and never backwards. Publication
 * fans out notifications to real people; un-publishing would leave those
 * copies sitting in inboxes referring to something that claims it was never
 * published. Archiving is the honest way to retire a notice.
 */
public enum NoticeStatus {

    /** Visible only to staff who can manage notices. Never fans out. */
    DRAFT,

    /** Released to its audience, and fanned out into notifications. */
    PUBLISHED,

    /** Withdrawn from the board. Notifications already sent are untouched. */
    ARCHIVED;

    public boolean isEditable() {
        return this == DRAFT;
    }
}
