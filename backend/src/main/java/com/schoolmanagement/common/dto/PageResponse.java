package com.schoolmanagement.common.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * The collection envelope returned by every list endpoint.
 *
 * <p>We do not return Spring Data's {@code Page} directly. Its JSON shape is an
 * implementation detail of the framework, it has changed between Spring
 * versions, and it exposes internals the client has no use for. This record is
 * our contract, and it is stable.
 *
 * @param content       the items on this page, already mapped to DTOs
 * @param page          zero-based page index
 * @param size          requested page size
 * @param totalElements total matching rows across all pages
 * @param totalPages    total number of pages
 * @param first         whether this is the first page
 * @param last          whether this is the last page
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    /** Wraps a page whose contents are already the correct type. */
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }

    /**
     * Wraps a page of entities, mapping each one to a DTO.
     *
     * <p>This overload exists so that entities never escape the service layer
     * by accident -- the mapping is part of building the response.
     */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(
                page.getContent().stream().map(mapper).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }
}
