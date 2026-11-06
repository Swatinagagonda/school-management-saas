package com.schoolmanagement.homework;

import java.util.List;

/** Homework to put in families' portal inboxes once the sending is saved. */
public record HomeworkInboxEvent(List<Long> studentIds, String title, String body) {
}
