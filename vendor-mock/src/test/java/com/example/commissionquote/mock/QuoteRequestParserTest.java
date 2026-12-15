package com.example.commissionquote.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class QuoteRequestParserTest {
  private final QuoteRequestParser parser = new QuoteRequestParser();

  @Test
  void parsesValidBody() {
    var parsed =
        parser.parse("{\"loanAmount\":25000000,\"loanTermInMonths\":72,\"riskBand\":\"LOW\"}");
    assertEquals(25_000_000L, parsed.loanAmountCents());
    assertEquals(72, parsed.loanTermInMonths());
    assertEquals("LOW", parsed.riskBand());
  }

  @Test
  void zeroAmountAndLongTermAreAcceptedByMock() {
    var parsed = parser.parse("{\"loanAmount\":0,\"loanTermInMonths\":999,\"riskBand\":\"HIGH\"}");
    assertEquals(0L, parsed.loanAmountCents());
    assertEquals(999, parsed.loanTermInMonths());
  }

  @Test
  void extraFieldsAreIgnored() {
    var parsed =
        parser.parse(
            "{\"loanAmount\":100,\"loanTermInMonths\":12,\"riskBand\":\"LOW\",\"extra\":true}");
    assertEquals(100L, parsed.loanAmountCents());
  }

  @Test
  void invalidBodiesThrow() {
    String[] bodies = {
      "",
      "   ",
      "not-json",
      "[]",
      "\"text\"",
      "{}",
      "{\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100.5,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":-1,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":\"100\",\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":99999999999999999999999,\"loanTermInMonths\":12,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":36.5,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":0,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":-3,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":9999999999,\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":\"60\",\"riskBand\":\"LOW\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":60}",
      "{\"loanAmount\":100,\"loanTermInMonths\":60,\"riskBand\":0}",
      "{\"loanAmount\":100,\"loanTermInMonths\":60,\"riskBand\":\"low\"}",
      "{\"loanAmount\":100,\"loanTermInMonths\":60,\"riskBand\":\"EXTREME\"}"
    };
    for (String body : bodies) {
      assertThrows(
          QuoteRequestParser.InvalidRequestException.class, () -> parser.parse(body), body);
    }
    assertThrows(
        QuoteRequestParser.InvalidRequestException.class, () -> parser.parse(null), "null body");
  }
}
