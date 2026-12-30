package org.yearup.models.dto;

import org.springframework.data.domain.Page;

import java.util.List;

// A stable JSON shape, independent of Spring Data's Page implementation
public record PageResponseDto<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
)
{
    public static <T> PageResponseDto<T> from(Page<T> page)
    {
        return new PageResponseDto<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
