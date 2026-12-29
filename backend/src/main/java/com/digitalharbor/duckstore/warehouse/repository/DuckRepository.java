package com.digitalharbor.duckstore.warehouse.repository;

import com.digitalharbor.duckstore.warehouse.api.Color;
import com.digitalharbor.duckstore.warehouse.api.Size;
import com.digitalharbor.duckstore.warehouse.entity.Duck;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Persistence of ducks. Every read excludes logically deleted rows. All values reach SQL as bound
 * parameters. The interface inherits no methods, so none of them can physically remove a row.
 */
public interface DuckRepository extends Repository<Duck, Long> {

    /** Writes pending changes now, so that conflicts surface in the caller. */
    void flush();

    /**
     * Inserts a duck, or adds the quantity to the active duck with the same color, size and price.
     *
     * <p>This is deliberately one statement. A select followed by an insert lets two concurrent
     * requests both find nothing. {@code ON CONFLICT} makes PostgreSQL decide under a row lock,
     * using the partial unique index {@code ux_duck_active_identity}. The version is incremented so
     * that an edit prepared before this addition cannot overwrite it.
     *
     * <p>Call it at most once per duck and transaction: a second call would return the values that
     * Hibernate already holds, not the ones in the database.
     *
     * @param color    color enum name
     * @param size     size enum name
     * @param price    unit price
     * @param quantity units to add
     * @return the stored row; its version is 0 only if it was newly inserted
     */
    @Query(value = """
            INSERT INTO duck (color, size, price, quantity)
            VALUES (:color, :size, :price, :quantity)
            ON CONFLICT (color, size, price) WHERE deleted = FALSE
            DO UPDATE SET quantity = duck.quantity + EXCLUDED.quantity,
                          version  = duck.version + 1
            RETURNING *
            """, nativeQuery = true)
    Duck addOrMerge(@Param("color") String color, @Param("size") String size,
            @Param("price") BigDecimal price, @Param("quantity") int quantity);

    /**
     * @param pageable paging and sort order
     * @return one page of active ducks
     */
    Page<Duck> findByDeletedFalse(Pageable pageable);

    /**
     * @param id duck id
     * @return the duck, unless it does not exist or is deleted
     */
    Optional<Duck> findByIdAndDeletedFalse(Long id);

    /**
     * Logically deletes an active duck, if it is still at the version the caller read. One statement,
     * so an addition cannot slip in between the check and the delete.
     *
     * @param id      duck id
     * @param version version the caller last read
     * @return 1 if the duck was deleted, 0 if it is missing, deleted or has changed
     */
    @Modifying
    @Query("""
            update Duck d set d.deleted = true, d.version = d.version + 1
            where d.id = :id and d.version = :version and d.deleted = false
            """)
    int softDelete(@Param("id") Long id, @Param("version") long version);

    /**
     * @param color duck color
     * @param size  duck size
     * @return prices of active, in-stock ducks, ascending
     */
    @Query("""
            select d.price from Duck d
            where d.color = :color and d.size = :size and d.deleted = false and d.quantity > 0
            order by d.price
            """)
    List<BigDecimal> findAvailablePrices(@Param("color") Color color, @Param("size") Size size);
}
