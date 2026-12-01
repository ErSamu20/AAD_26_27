package com.ersamu20.aad_ra2_act1.repository;

import com.ersamu20.aad_ra2_act1.model.Product;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Acceso a datos de la tabla "producto" con Spring JDBC (JdbcTemplate).
 * Mismo patrón que StoreRepository. Diferencia: el precio es NUMERIC en la BD,
 * así que se lee como BigDecimal (decimales exactos, imprescindible con dinero).
 */
@Repository
@RequiredArgsConstructor    // Constructor con JdbcTemplate: Spring lo inyecta
public class ProductRepository implements CrudRepository<Product, Long> {

    /** RowMapper: convierte UNA fila del ResultSet en un Product (JdbcTemplate hace el bucle). */
    private static final RowMapper<Product> PRODUCT_ROW_MAPPER = (rs, rowNum) -> Product.builder()
            .id(rs.getLong("id_producto"))
            .sku(rs.getString("sku"))
            .name(rs.getString("nombre"))
            .price(rs.getBigDecimal("precio"))     // NUMERIC -> BigDecimal exacto
            .build();

    private final JdbcTemplate jdbcTemplate;

    @Override
    public Product create(Product product) {
        // Validación previa: sin producto no hay nada que insertar
        if (product == null) {
            throw new IllegalArgumentException("El producto a crear no puede ser null");
        }

        // RETURNING devuelve el id generado en la misma sentencia
        String sql = """
                INSERT INTO producto (sku, nombre, precio)
                VALUES (?, ?, ?)
                RETURNING id_producto
                """;

        Long generatedId = jdbcTemplate.queryForObject(
                sql, Long.class, product.sku(), product.name(), product.price());

        return Product.builder()
                .id(generatedId)
                .sku(product.sku())
                .name(product.name())
                .price(product.price())
                .build();
    }

    @Override
    public Product findById(Long id) {
        // Sin id no puede existir ningún producto
        if (id == null) {
            return null;
        }

        String sql = """
                SELECT id_producto, sku, nombre, precio
                FROM producto
                WHERE id_producto = ?
                """;

        // query() devuelve lista (vacía si no existe); queryForObject lanzaría excepción
        List<Product> products = jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER, id);
        return products.isEmpty() ? null : products.get(0);
    }

    @Override
    public List<Product> findAll() {
        String sql = """
                SELECT id_producto, sku, nombre, precio
                FROM producto
                ORDER BY id_producto
                """;

        return jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER);
    }

    @Override
    public boolean update(Product product) {
        // Para actualizar hace falta el producto y su id (se usa en el WHERE)
        if (product == null || product.id() == null) {
            throw new IllegalArgumentException("Para actualizar un producto hace falta el producto y su id");
        }

        String sql = """
                UPDATE producto
                SET sku = ?, nombre = ?, precio = ?
                WHERE id_producto = ?
                """;

        return jdbcTemplate.update(sql,
                product.sku(), product.name(), product.price(), product.id()) > 0;
    }

    /**
     * Borra un producto. Si ya aparece en alguna línea de detalle_venta, la BD lo impide
     * (ON DELETE RESTRICT) y Spring lanza DataIntegrityViolationException.
     */
    @Override
    public boolean delete(Long id) {
        // Sin id no hay nada que borrar
        if (id == null) {
            return false;
        }

        return jdbcTemplate.update("DELETE FROM producto WHERE id_producto = ?", id) > 0;
    }
}