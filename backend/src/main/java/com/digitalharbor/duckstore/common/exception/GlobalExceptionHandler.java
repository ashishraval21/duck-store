package com.digitalharbor.duckstore.common.exception;

import com.fasterxml.jackson.core.exc.StreamConstraintsException;
import com.fasterxml.jackson.databind.JsonMappingException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.hibernate.TransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every failure into an RFC 7807 problem response with a stable {@code code}.
 * Extending {@link ResponseEntityExceptionHandler} keeps the correct statuses for framework
 * errors (405, 415 and so on). Internal details are logged, never returned.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** One rejected input field. */
    record FieldViolation(String field, String message) {
    }

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex) {
        ProblemDetail problem = problem(ex.code(), ex.getMessage());
        ex.details().forEach(problem::setProperty);
        return ResponseEntity.status(ex.code().status()).body(problem);
    }

    /** The database cannot be reached: tell clients and load balancers that retrying later may work. */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ResponseEntity<ProblemDetail> handleDatabaseUnavailable(Exception ex) {
        log.error("Database unavailable", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(problem(ErrorCode.SERVICE_UNAVAILABLE, "The service is temporarily unavailable"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        if (isTransientDatabaseFailure(ex)) {
            return handleDatabaseUnavailable(ex);
        }
        log.error("Unhandled error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(problem(ErrorCode.INTERNAL_ERROR, "An unexpected error occurred"));
    }

    /**
     * Failures that a later retry may not meet: the configured timeouts (lock_not_available,
     * query_canceled), a deadlock (two edits exchanging the prices of two ducks), and a connection
     * lost or shut down under a running request (class 08 and the 57P operator-intervention codes).
     * When the connection is gone, the rollback fails too and hides the original error; that failed
     * rollback is then the evidence.
     */
    private static boolean isTransientDatabaseFailure(Exception ex) {
        if (!(NestedExceptionUtils.getMostSpecificCause(ex) instanceof SQLException sql)) {
            return false;
        }
        if (ex.getCause() instanceof TransactionException) {
            return true;
        }
        if (sql.getSQLState() == null) {
            return false;
        }
        String state = sql.getSQLState();
        return state.startsWith("08") || state.startsWith("57P") || state.equals("40P01") || state.equals("55P03")
                || state.equals("57014");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldViolation(e.getField(), e.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = ex.getParameterValidationResults().stream()
                .flatMap(GlobalExceptionHandler::violations)
                .toList();
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    /**
     * A constrained header or query parameter makes Spring validate the whole method at once, body
     * included; body violations still have to be reported under their field names, and a header under
     * the name the client sent.
     */
    private static Stream<FieldViolation> violations(ParameterValidationResult result) {
        if (result instanceof ParameterErrors body) {
            return body.getFieldErrors().stream()
                    .map(e -> new FieldViolation(e.getField(), e.getDefaultMessage()));
        }
        MethodParameter parameter = result.getMethodParameter();
        RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
        String name = header == null ? parameter.getParameterName() : header.name();
        return result.getResolvableErrors().stream()
                .map(e -> new FieldViolation(name, e.getDefaultMessage()));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // The parser has other limits too, such as the digits of a number; only this one is about size.
        if (NestedExceptionUtils.getMostSpecificCause(ex) instanceof StreamConstraintsException limit
                && limit.getMessage().startsWith("Document length")) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                    .body(problem(ErrorCode.PAYLOAD_TOO_LARGE, "Request body is too large"));
        }
        // The parser message names internal classes, so only the field path is taken from it.
        ProblemDetail problem = problem(ErrorCode.MALFORMED_REQUEST,
                "Request body is not valid JSON, or has an unknown field or a value of the wrong type");
        if (ex.getCause() instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            String field = mapping.getPath().stream()
                    .map(JsonMappingException.Reference::getFieldName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining("."));
            problem.setProperty("errors", List.of(new FieldViolation(field, "is unknown or has an invalid value")));
        }
        return ResponseEntity.badRequest().body(problem);
    }

    /** Gives framework-generated problems (404 path, 405, 415, type mismatch) a code too. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
            HttpStatus resolved = HttpStatus.resolve(status.value());
            problem.setProperty("code", resolved == null ? "ERROR" : resolved.name());
        }
        return response;
    }

    private ProblemDetail validationProblem(List<FieldViolation> errors) {
        ProblemDetail problem = problem(ErrorCode.VALIDATION_FAILED, "Request validation failed");
        problem.setProperty("errors", errors);
        return problem;
    }

    private ProblemDetail problem(ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setProperty("code", code.name());
        return problem;
    }
}
