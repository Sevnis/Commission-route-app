package com.example.commissionquote.domain;

/**
 * A validated quote request in domain terms. Money is integer cents: the wire field {@code
 * loanAmount} carries cents (see README money-units note), so $100 is {@code 10000} here.
 *
 * @param loanAmountCents loan amount in integer cents
 * @param loanTermInMonths loan term in months, 12 to 480
 * @param riskBand risk band
 * @param applicationId optional caller application ID, not sent to the vendor
 */
public record QuoteRequest(
    long loanAmountCents, int loanTermInMonths, RiskBand riskBand, String applicationId) {}
