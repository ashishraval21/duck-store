package com.digitalharbor.duckstore.warehouse.controller;

import com.digitalharbor.duckstore.warehouse.dto.AddDuckRequest;
import com.digitalharbor.duckstore.warehouse.dto.DuckPageResponse;
import com.digitalharbor.duckstore.warehouse.dto.DuckResponse;
import com.digitalharbor.duckstore.warehouse.dto.UpdateDuckRequest;
import com.digitalharbor.duckstore.warehouse.service.DuckService;
import com.digitalharbor.duckstore.warehouse.service.IdempotentAddService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** REST interface of the warehouse. Validates input and maps outcomes to HTTP; no business rules. */
@RestController
@RequestMapping("/api/v1/ducks")
@Tag(name = "Warehouse")
public class DuckController {

    private final DuckService ducks;
    private final IdempotentAddService adds;

    DuckController(DuckService ducks, IdempotentAddService adds) {
        this.ducks = ducks;
        this.adds = adds;
    }

    /**
     * @param page      zero-based page index
     * @param size      page size, 1 to 100
     * @param direction {@code asc} or {@code desc} by quantity
     * @return a page of active ducks
     */
    @GetMapping
    @Operation(summary = "List active ducks sorted by quantity")
    public DuckPageResponse list(
            @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "asc") @Pattern(regexp = "(?i)asc|desc") String direction) {
        return ducks.list(page, size, Sort.Direction.fromString(direction));
    }

    /**
     * @param idempotencyKey optional; repeating a request with the same key does not add again
     * @param request        stock to add
     * @return 201 with the new duck, or 200 with the existing duck whose quantity was increased
     */
    @PostMapping
    @Operation(summary = "Add stock, merging with an existing duck of the same color, size and price")
    @ApiResponse(responseCode = "201", description = "A new duck was created")
    @ApiResponse(responseCode = "200", description = "Quantity was added to an existing duck")
    @ApiResponse(responseCode = "409", description = "QUANTITY_LIMIT_EXCEEDED")
    @ApiResponse(responseCode = "422", description = "IDEMPOTENCY_KEY_REUSED")
    public ResponseEntity<DuckResponse> add(
            @RequestHeader(name = "Idempotency-Key", required = false)
            @Pattern(regexp = "[!-~]{1,100}", message = "must be 1 to 100 visible ASCII characters")
            String idempotencyKey,
            @Valid @RequestBody AddDuckRequest request) {
        DuckService.AddResult result = adds.add(idempotencyKey, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.duck());
    }

    /**
     * @param id      duck id
     * @param request new price and quantity with the last read version
     * @return the updated duck
     */
    @PutMapping("/{id}")
    @Operation(summary = "Change price and quantity")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "DUCK_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "STALE_VERSION or DUPLICATE_DUCK")
    public DuckResponse update(@PathVariable Long id, @Valid @RequestBody UpdateDuckRequest request) {
        return ducks.update(id, request);
    }

    /**
     * @param id      duck id
     * @param version version the caller last read; a changed duck is not deleted
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Logically delete a duck")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "DUCK_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "STALE_VERSION")
    public void delete(@PathVariable Long id, @RequestParam long version) {
        ducks.delete(id, version);
    }
}
