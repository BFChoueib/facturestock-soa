package com.choueib.facturestock.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record InvoiceRequest(
        @NotNull(message = "is required") Long clientId,
        @NotEmpty(message = "must contain at least one line") List<@Valid LineRequest> lines) {

    public record LineRequest(
            @NotNull(message = "is required") Long productId,
            @Min(value = 1, message = "must be at least 1") int quantity) {
    }
}