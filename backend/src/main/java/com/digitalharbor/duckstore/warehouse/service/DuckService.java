package com.digitalharbor.duckstore.warehouse.service;

import com.digitalharbor.duckstore.common.exception.BusinessException;
import com.digitalharbor.duckstore.common.exception.ErrorCode;
import com.digitalharbor.duckstore.warehouse.dto.AddDuckRequest;
import com.digitalharbor.duckstore.warehouse.dto.DuckPageResponse;
import com.digitalharbor.duckstore.warehouse.dto.DuckResponse;
import com.digitalharbor.duckstore.warehouse.dto.UpdateDuckRequest;
import com.digitalharbor.duckstore.warehouse.entity.Duck;
import com.digitalharbor.duckstore.warehouse.repository.DuckRepository;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Warehouse inventory operations. Each public method is one transaction.
 *
 * <p>Correctness under concurrency is delegated to the database (unique index, atomic statements,
 * version column). There is no application-level locking on purpose: it would not hold across
 * several application instances.
 */
@Service
public class DuckService {

    private static final Logger log = LoggerFactory.getLogger(DuckService.class);

    /** PostgreSQL "numeric_value_out_of_range". */
    private static final String SQL_STATE_OUT_OF_RANGE = "22003";

    private final DuckRepository ducks;

    DuckService(DuckRepository ducks) {
        this.ducks = ducks;
    }

    /**
     * Outcome of an add.
     *
     * @param duck    the stored duck after the operation
     * @param created true if a new record was inserted, false if stock was merged into one
     */
    public record AddResult(DuckResponse duck, boolean created) {
    }

    /**
     * Lists active ducks ordered by quantity, then id so that paging is stable.
     *
     * @param page      zero-based page index
     * @param size      page size
     * @param direction quantity sort direction
     * @return the requested page
     */
    @Transactional(readOnly = true)
    public DuckPageResponse list(int page, int size, Sort.Direction direction) {
        Sort sort = Sort.by(direction, "quantity").and(Sort.by("id"));
        Page<Duck> result = ducks.findByDeletedFalse(PageRequest.of(page, size, sort));
        return new DuckPageResponse(result.map(DuckResponse::from).getContent(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    /**
     * Adds stock while preserving the merge rule: an active duck with the same color, size and
     * price receives the quantity; otherwise a record is created. Repeating the call adds the
     * stock again; {@link IdempotentAddService} guards retries.
     *
     * @param request validated stock to add
     * @return the resulting duck and whether it was created
     * @throws BusinessException {@code QUANTITY_LIMIT_EXCEEDED} if the sum exceeds the column range
     */
    @Transactional
    public AddResult add(AddDuckRequest request) {
        try {
            Duck duck = ducks.addOrMerge(request.color().name(), request.size().name(),
                    request.price(), request.quantity());
            boolean created = duck.getVersion() == 0;
            log.info("Duck {} {} with {} units", duck.getId(), created ? "created" : "restocked",
                    request.quantity());
            return new AddResult(DuckResponse.from(duck), created);
        } catch (DataIntegrityViolationException ex) {
            if (NestedExceptionUtils.getMostSpecificCause(ex) instanceof SQLException sql
                    && SQL_STATE_OUT_OF_RANGE.equals(sql.getSQLState())) {
                throw new BusinessException(ErrorCode.QUANTITY_LIMIT_EXCEEDED,
                        "Adding this quantity would exceed the maximum stock of one duck");
            }
            throw ex;
        }
    }

    /**
     * Changes price and quantity of an active duck.
     *
     * @param id      duck id
     * @param request new values and the version they were based on
     * @return the updated duck
     * @throws BusinessException {@code DUCK_NOT_FOUND}; {@code STALE_VERSION} if the duck changed
     *                           since it was read; {@code DUPLICATE_DUCK} if the new price collides
     *                           with another active duck of the same color and size
     */
    @Transactional
    public DuckResponse update(Long id, UpdateDuckRequest request) {
        Duck duck = ducks.findByIdAndDeletedFalse(id).orElseThrow(() -> notFound(id));
        if (duck.getVersion() != request.version()) {
            throw stale();
        }
        duck.changePriceAndQuantity(request.price(), request.quantity());
        try {
            // Flush here so that conflicts surface inside this method and can be translated.
            ducks.flush();
        } catch (OptimisticLockingFailureException ex) {
            throw stale();
        } catch (DataIntegrityViolationException ex) {
            // The request is range-checked, so the only constraint left to violate is the unique index.
            throw new BusinessException(ErrorCode.DUPLICATE_DUCK,
                    "Another duck with this color, size and price already exists");
        }
        log.info("Duck {} updated", id);
        return DuckResponse.from(duck);
    }

    /**
     * Logically deletes a duck. The row stays in the database.
     *
     * @param id      duck id
     * @param version version the caller last read
     * @throws BusinessException {@code DUCK_NOT_FOUND} if there is no active duck with this id;
     *                           {@code STALE_VERSION} if it changed since it was read
     */
    @Transactional
    public void delete(Long id, long version) {
        if (ducks.softDelete(id, version) == 0) {
            throw ducks.findByIdAndDeletedFalse(id).isPresent() ? stale() : notFound(id);
        }
        log.info("Duck {} deleted", id);
    }

    private static BusinessException notFound(Long id) {
        return new BusinessException(ErrorCode.DUCK_NOT_FOUND, "Duck " + id + " does not exist");
    }

    private static BusinessException stale() {
        return new BusinessException(ErrorCode.STALE_VERSION,
                "The duck was changed by someone else. Reload it and try again");
    }
}
