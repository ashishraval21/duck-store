package com.digitalharbor.duckstore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Duck Store modular monolith: the {@code warehouse} and {@code store}
 * modules share one application and one database.
 */
@SpringBootApplication
public class DuckStoreApplication {

    /**
     * Starts the application.
     *
     * @param args standard Spring Boot command line arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(DuckStoreApplication.class, args);
    }
}
