package com.example.commissionquote.vendor;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/**
 * Vendor quote response. The wire field {@code totalCommission} carries integer cents. Unknown
 * fields in the vendor response are ignored.
 *
 * @param quoteId vendor quote ID
 * @param commissionRate commission rate as a decimal fraction
 * @param totalCommission total commission in integer cents
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VendorQuoteResponse(
    String quoteId, BigDecimal commissionRate, Long totalCommission) {}
