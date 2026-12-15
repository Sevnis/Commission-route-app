package com.example.commissionquote;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Spring Boot application entry point for the commission quote backend. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CommissionQuoteApplication {
  /**
   * Starts the Spring Boot application.
   *
   * @param args command line arguments
   */
  public static void main(String[] args) {
    SpringApplication.run(CommissionQuoteApplication.class, args);
  }
}
