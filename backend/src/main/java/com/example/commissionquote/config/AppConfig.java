package com.example.commissionquote.config;

import java.time.Clock;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/** Shared beans: the UTC clock and record-ID supplier injected into the application layer. */
@Configuration
public class AppConfig {

  /**
   * Returns the UTC clock used for record timestamps.
   *
   * @return the system UTC clock
   */
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }

  /**
   * Returns the record-ID supplier.
   *
   * @return a supplier of random UUIDs
   */
  @Bean
  public Supplier<UUID> idSupplier() {
    return UUID::randomUUID;
  }

  /**
   * Rejects numeric strings for integer fields: Jackson otherwise coerces {@code "10000"} to {@code
   * 10000}, but the contract type is integer (AC-10 wrong-type amounts are 400).
   *
   * @return the strict-coercion customizer
   */
  @Bean
  public JsonMapperBuilderCustomizer strictIntegerCoercion() {
    return builder ->
        builder.withCoercionConfig(
            LogicalType.Integer,
            config -> config.setCoercion(CoercionInputShape.String, CoercionAction.Fail));
  }
}
