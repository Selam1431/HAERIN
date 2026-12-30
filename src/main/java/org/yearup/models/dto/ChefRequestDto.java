package org.yearup.models.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

// A new request has a message. A refinement also has the last criteria, and
// may leave the message out when the customer only changed a filter.
public record ChefRequestDto(
        @Size(max = 300, message = "The message can have up to 300 characters")
        String message,

        @Valid
        ChefCriteriaDto criteria,

        @Min(value = 1, message = "Limit must be from 1 to 10")
        @Max(value = 10, message = "Limit must be from 1 to 10")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer limit
)
{
    public ChefRequestDto
    {
        message = message == null ? "" : message.strip();
        criteria = criteria == null ? ChefCriteriaDto.EMPTY : criteria;
        limit = limit == null ? 6 : limit;
    }

    @JsonAnySetter
    void rejectUnknownField(String name, Object value)
    {
        throw new IllegalArgumentException("Unknown field");
    }
}
