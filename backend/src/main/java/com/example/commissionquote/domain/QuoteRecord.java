package com.example.commissionquote.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The flat record of one quote request and its outcome: the API response shape and the future
 * database row (spec doc 02 §6). Wire money fields ({@code loanAmount}, {@code totalCommission})
 * are integer cents; component names here say so explicitly.
 *
 * @param recordId unique record ID, also the vendor idempotency key
 * @param createdAt when the record was created (UTC)
 * @param correlationId correlation ID for the request (header only, not in the response body)
 * @param requestedBy caller identity, empty until sign-in exists
 * @param applicationId optional caller application ID
 * @param loanAmountCents loan amount in integer cents
 * @param loanTermInMonths loan term in months
 * @param riskBand risk band
 * @param currency currency code, AUD
 * @param outcome quote outcome
 * @param quoteId vendor quote ID, null unless the vendor produced a quote
 * @param commissionRate commission rate as a decimal fraction, null when no quote
 * @param totalCommissionCents total commission in integer cents, null when no quote
 */
public record QuoteRecord(
    UUID recordId,
    Instant createdAt,
    String correlationId,
    String requestedBy,
    String applicationId,
    long loanAmountCents,
    int loanTermInMonths,
    RiskBand riskBand,
    String currency,
    Outcome outcome,
    String quoteId,
    BigDecimal commissionRate,
    Long totalCommissionCents) {}
