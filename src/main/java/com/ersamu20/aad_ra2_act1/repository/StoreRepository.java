package com.ersamu20.aad_ra2_act1.repository;

import com.ersamu20.aad_ra2_act1.model.Store;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Acceso a datos de la tabla "tienda" con Spring JDBC (JdbcTemplate).
 * JdbcTemplate se encarga de abrir y devolver la conexión del pool, preparar la sentencia, cerrar los
 * recursos y traducir las SQLException a DataAccessException (excepciones no comprobadas).
 * Los valores siguen viajando como parámetros (?), así que no hay inyección SQL.
 */
@Repository
@RequiredArgsConstructor    // Constructor con JdbcTemplate (atributo final): Spring lo inyecta
public class StoreRepository implements CrudRepository<Store, Long> {

    /**
     * RowMapper: convierte UNA fila del ResultSet en un Store. JdbcTemplate lo llama por cada fila
     * y se encarga del bucle while (rs.next()) que antes escribíamos a mano.
     */
    private static final RowMapper<Store> STORE_ROW_MAPPER = (rs, rowNum) -> Store.builder()
            .id(rs.getLong("id_tienda"))
            .code(rs.getString("codigo"))
            .name(rs.getString("nombre"))
            .country(rs.getString("pais"))
            .region(rs.getString("region"))
            .build();

    private final JdbcTemplate jdbcTemplate;

    @Override
    public Store create(Store store) {
        // Validación previa: sin tienda no hay nada que insertar (evita un NullPointerException)
        if (store == null) {
            throw new IllegalArgumentException("La tienda a crear no puede ser null");
        }

        // INSERT ... RETURNING: PostgreSQL devuelve el id_tienda generado en la misma sentencia
        String sql = """
                INSERT INTO tienda (codigo, nombre, pais, region)
                VALUES (?, ?, ?, ?)
                RETURNING id_tienda
                """;

        Long generatedId = jdbcTemplate.queryForObject(
                sql, Long.class, store.code(), store.name(), store.country(), store.region());

        return Store.builder()
                .id(generatedId)
                .code(store.code())
                .name(store.name())
                .country(store.country())
                .region(store.region())
                .build();
    }

    @Override
    public Store findById(Long id) {
        // Sin id no puede existir ninguna tienda
        if (id == null) {
            return null;
        }

        String sql = """
                SELECT id_tienda, codigo, nombre, pais, region
                FROM tienda
                WHERE id_tienda = ?
                """;

        // query() devuelve una lista (vacía si no hay fila). Usamos esto en vez de queryForObject,
        // que lanzaría EmptyResultDataAccessException si la tienda no existe.
        List<Store> stores = jdbcTemplate.query(sql, STORE_ROW_MAPPER, id);
        return stores.isEmpty() ? null : stores.get(0);
    }

    @Override
    public List<Store> findAll() {
        String sql = """
                SELECT id_tienda, codigo, nombre, pais, region
                FROM tienda
                ORDER BY id_tienda
                """;

        return jdbcTemplate.query(sql, STORE_ROW_MAPPER);
    }

    @Override
    public boolean update(Store store) {
        // Para actualizar hace falta la tienda y su id (se usa en el WHERE)
        if (store == null || store.id() == null) {
            throw new IllegalArgumentException("Para actualizar una tienda hace falta la tienda y su id");
        }

        String sql = """
                UPDATE tienda
                SET codigo = ?, nombre = ?, pais = ?, region = ?
                WHERE id_tienda = ?
                """;

        // update() devuelve el número de filas afectadas
        return jdbcTemplate.update(sql,
                store.code(), store.name(), store.country(), store.region(), store.id()) > 0;
    }

    @Override
    public boolean delete(Long id) {
        // Sin id no hay nada que borrar
        if (id == null) {
            return false;
        }

        return jdbcTemplate.update("DELETE FROM tienda WHERE id_tienda = ?", id) > 0;
    }
}