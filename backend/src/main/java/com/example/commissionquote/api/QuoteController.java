package com.example.commissionquote.api;

import com.example.commissionquote.application.QuoteService;
import com.example.commissionquote.domain.QuoteRecord;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoint that accepts commission quote requests. */
@RestController
@RequestMapping("/api/v1/quotes")
@RequiredArgsConstructor
public class QuoteController {
  private final QuoteService service;

  /**
   * Generates a commission quote for the given loan request.
   *
   * @param req the validated quote request
   * @return the quote response mapped from the recorded quote
   */
  @PostMapping
  public QuoteResponse quote(@Valid @RequestBody QuoteRequest req) {
    QuoteRecord record =
        service.quote(
            new com.example.commissionquote.domain.QuoteRequest(
                req.loanAmount(), req.loanTermInMonths(), req.riskBand(), req.applicationId()));
    return QuoteResponse.from(record);
  }
}
