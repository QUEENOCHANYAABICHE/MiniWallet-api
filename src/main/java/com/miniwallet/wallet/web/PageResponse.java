package com.miniwallet.wallet.web;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** A stable page shape that does not leak Spring Data internals into the API contract. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages,
                              boolean hasNext) {

    static <S, T> PageResponse<T> from(Page<S> page, Function<S, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(),
                page.getSize(), page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }
}
