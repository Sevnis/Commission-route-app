package com.example.commissionquote.domain;

/** Sink for completed quote records. The MVP implementation logs each record. */
public interface QuoteRecorder {

  /**
   * Records one completed quote. Called before the response is returned; if recording fails the
   * exception propagates and the request fails (a quote is never shown without being recorded).
   *
   * @param record the completed quote record
   */
  void record(QuoteRecord record);
}
