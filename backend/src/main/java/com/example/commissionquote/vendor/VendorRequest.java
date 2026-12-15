package com.example.commissionquote.vendor;

import com.example.commissionquote.domain.RiskBand;

/**
 * Vendor quote request payload. The wire field {@code loanAmount} carries integer cents (the agreed
 * cents design; see the README money-units note). The caller's application ID is never sent to the
 * vendor.
 *
 * @param loanAmount loan amount in integer cents
 * @param loanTermInMonths loan term in months
 * @param riskBand risk band
 */
public record VendorRequest(long loanAmount, int loanTermInMonths, RiskBand riskBand) {}
