package com.digitalharbor.duckstore.common.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.CannotCreateTransactionException;

/** A database outage is reported as temporary, without leaking connection details. */
class DatabaseUnavailableTest {

    @Test
    void answers503WithoutInternalDetails() {
        var response = new GlobalExceptionHandler().handleDatabaseUnavailable(
                new CannotCreateTransactionException("Connection to db:5432 refused"));

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody().getDetail()).doesNotContain("5432");
        assertThat(response.getBody().getProperties()).containsEntry("code", "SERVICE_UNAVAILABLE");
    }
}
