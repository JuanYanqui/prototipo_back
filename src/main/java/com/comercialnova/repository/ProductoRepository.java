package com.comercialnova.repository;

import com.comercialnova.model.Producto;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

    List<Producto> findAllByOrderByNombreAsc();

    @Modifying(flushAutomatically = true)
    @Query("UPDATE Producto p SET p.stock = p.stock - :cantidad, p.version = p.version + 1 "
         + "WHERE p.id = :id AND p.stock >= :cantidad")
    int descontarStock(@Param("id") Long id, @Param("cantidad") int cantidad);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Producto p SET p.stock = p.stock + :delta, p.version = p.version + 1 "
         + "WHERE p.id = :id AND p.stock + :delta >= 0")
    int moverStock(@Param("id") Long id, @Param("delta") int delta);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Producto p SET p.stock = p.stock + :delta, p.version = p.version + 1 "
         + "WHERE p.id = :id AND p.version = :version AND p.stock + :delta >= 0")
    int moverStockConVersion(@Param("id") Long id, @Param("delta") int delta, @Param("version") Long version);
}
