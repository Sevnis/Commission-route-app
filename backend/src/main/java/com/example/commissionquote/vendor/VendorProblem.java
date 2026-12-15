package com.example.commissionquote.vendor;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Vendor problem body; only the stable {@code code} is read. Unknown fields are ignored.
 *
 * @param code vendor problem code
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VendorProblem(String code) {}
