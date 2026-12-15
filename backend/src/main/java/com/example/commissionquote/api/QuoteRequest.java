package com.example.commissionquote.api;

import com.example.commissionquote.domain.RiskBand;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Quote request body. Money note: the {@code loanAmount} field carries integer cents (for example
 * $100 is {@code 10000}), per the agreed cents design — see the README money-units note. Unknown
 * JSON fields are rejected.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record QuoteRequest(
    @NotNull @Min(0) @Max(99_999_999_999_999L) Long loanAmount,
    @NotNull(message = "must be between 12 and 480")
        @Min(value = 12, message = "must be between 12 and 480")
        @Max(value = 480, message = "must be between 12 and 480")
        Integer loanTermInMonths,
    @NotNull RiskBand riskBand,
    @Size(max = 50) @Pattern(regexp = "^[A-Za-z0-9._-]+$") String applicationId) {}
