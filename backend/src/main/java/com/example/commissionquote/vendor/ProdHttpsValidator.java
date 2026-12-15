package com.example.commissionquote.vendor;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * With the {@code prod} profile active, stops startup unless the vendor base URL uses HTTPS
 * (NFR-11). Plain HTTP remains allowed for the local vendor mock in other profiles.
 */
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ProdHttpsValidator {
  private final VendorProperties properties;

  /** Fails startup when the vendor base URL is not HTTPS. */
  @PostConstruct
  public void validate() {
    String baseUrl = properties.baseUrl();
    if (baseUrl == null || !baseUrl.startsWith("https://")) {
      throw new IllegalStateException(
          "vendor.base-url must use HTTPS when the prod profile is active");
    }
  }
}
