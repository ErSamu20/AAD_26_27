package com.ersamu20.aad_ra2_act1.repository;

import com.ersamu20.aad_ra2_act1.model.Sale;
import com.ersamu20.aad_ra2_act1.model.SaleDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.SimpleJdbcCall;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Acceso a datos de las tablas "venta" (cabecera) y "detalle_venta" (líneas), más la
 * invocación de la función almacenada calcular_total_ventas_tienda con SimpleJdbcCall.
 * Implementa el CRUD genérico sobre la cabecera; las líneas de detalle se insertan en lote con createDetails.
 */
@Repository
public class SaleRepository implements CrudRepository<Sale, Long> {

    /** RowMapper: convierte UNA fila de "venta" en una Sale (fecha_venta puede ser NULL en la BD). */
    private static final RowMapper<Sale> SALE_ROW_MAPPER = (rs, rowNum) -> {
        Timestamp timestamp = rs.getTimestamp("fecha_venta");
        return Sale.builder()
                .id(rs.getLong("id_venta"))
                .storeId(rs.getLong("id_tienda"))
                .saleDate(timestamp != null ? timestamp.toLocalDateTime() : null)
                .total(rs.getBigDecimal("total"))
                .build();
    };

    private final JdbcTemplate jdbcTemplate;

    /**
     * SimpleJdbcCall: llamador de la función almacenada. Se configura una vez (aquí, en el constructor)
     * y se reutiliza. Al ejecutarse por primera vez consulta los metadatos de la BD para conocer los
     * parámetros de la función, y construye él solo la sentencia { ? = call calcular_total_ventas_tienda(?) }.
     */
    private final SimpleJdbcCall totalSalesCall;

    public SaleRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.totalSalesCall = new SimpleJdbcCall(jdbcTemplate)
                .withFunctionName("calcular_total_ventas_tienda");   // es una FUNCIÓN (devuelve valor), no un procedimiento
    }

    /**
     * Inserta la cabecera de la venta y devuelve la venta con el ID generado.
     * Si la venta no trae fecha, se pone la actual (equivale al DEFAULT de la columna).
     */
    @Override
    public Sale create(Sale sale) {
        // La cabecera necesita la tienda a la que pertenece (FK id_tienda)
        if (sale == null || sale.storeId() == null) {
            throw new IllegalArgumentException("La venta a crear necesita el id de la tienda");
        }

        String sql = """
                INSERT INTO venta (id_tienda, fecha_venta, total)
                VALUES (?, ?, ?)
                RETURNING id_venta
                """;

        LocalDateTime saleDate = sale.saleDate() != null ? sale.saleDate() : LocalDateTime.now();

        Long generatedId = jdbcTemplate.queryForObject(
                sql, Long.class,
                sale.storeId(), Timestamp.valueOf(saleDate), sale.total());   // LocalDateTime -> Timestamp (JDBC)

        return Sale.builder()
                .id(generatedId)
                .storeId(sale.storeId())
                .saleDate(saleDate)
                .total(sale.total())
                .build();
    }

    /**
     * Inserta varias líneas de detalle en LOTE (batch) con batchUpdate: Spring acumula las filas
     * y las envía juntas, lo que reduce los viajes a la base de datos.
     * El id de la venta se toma del parámetro saleId (no de cada SaleDetail).
     */
    public void createDetails(Long saleId, List<SaleDetail> details) {
        // Validamos TODO antes de tocar la BD, para fallar pronto y con un mensaje claro
        if (saleId == null) {
            throw new IllegalArgumentException("Las líneas de detalle necesitan el id de la venta");
        }
        if (details == null) {
            throw new IllegalArgumentException("La lista de líneas de detalle no puede ser null");
        }
        for (SaleDetail detail : details) {
            if (detail == null || detail.productId() == null || detail.quantity() == null) {
                throw new IllegalArgumentException("Cada línea de detalle necesita producto y cantidad");
            }
        }
        // Nada que insertar: evitamos un batch de tamaño 0
        if (details.isEmpty()) {
            return;
        }

        String sql = """
                INSERT INTO detalle_venta (id_venta, id_producto, cantidad, precio_unitario)
                VALUES (?, ?, ?, ?)
                """;

        // El lambda rellena los parámetros de CADA línea; el tercer argumento es el tamaño del lote.
        // Si alguna fila viola una restricción (FK, CHECK), lanza DataAccessException.
        jdbcTemplate.batchUpdate(sql, details, details.size(), (ps, detail) -> {
            ps.setLong(1, saleId);
            ps.setLong(2, detail.productId());
            ps.setInt(3, detail.quantity());
            ps.setBigDecimal(4, detail.unitPrice());
        });
    }

    /** Devuelve la venta (solo cabecera) o null si no existe. */
    @Override
    public Sale findById(Long id) {
        // Sin id no puede existir ninguna venta
        if (id == null) {
            return null;
        }

        String sql = """
                SELECT id_venta, id_tienda, fecha_venta, total
                FROM venta
                WHERE id_venta = ?
                """;

        List<Sale> sales = jdbcTemplate.query(sql, SALE_ROW_MAPPER, id);
        return sales.isEmpty() ? null : sales.get(0);
    }

    @Override
    public List<Sale> findAll() {
        String sql = """
                SELECT id_venta, id_tienda, fecha_venta, total
                FROM venta
                ORDER BY id_venta
                """;

        return jdbcTemplate.query(sql, SALE_ROW_MAPPER);
    }

    /**
     * Actualiza id_tienda y total de una venta. No toca fecha_venta: la fecha de una venta no cambia
     * al corregir sus datos. Devuelve true si se actualizó alguna fila.
     */
    @Override
    public boolean update(Sale sale) {
        // Hace falta la venta, su id (WHERE) y la tienda (columna NOT NULL)
        if (sale == null || sale.id() == null || sale.storeId() == null) {
            throw new IllegalArgumentException("Para actualizar una venta hacen falta su id y el id de la tienda");
        }

        String sql = """
                UPDATE venta
                SET id_tienda = ?, total = ?
                WHERE id_venta = ?
                """;

        return jdbcTemplate.update(sql, sale.storeId(), sale.total(), sale.id()) > 0;
    }

    /**
     * Borra una venta. Sus líneas de detalle se borran solas (ON DELETE CASCADE en detalle_venta).
     * Devuelve false si la venta no existe (o el id es null).
     */
    @Override
    public boolean delete(Long id) {
        if (id == null) {
            return false;
        }

        return jdbcTemplate.update("DELETE FROM venta WHERE id_venta = ?", id) > 0;
    }

    /**
     * Invoca la función PL/pgSQL calcular_total_ventas_tienda con SimpleJdbcCall.
     * executeFunction(tipoDeRetorno, parámetros...) ejecuta la función y devuelve su valor.
     * La función declara el parámetro como INT, por eso pasamos storeId.intValue() (un int).
     */
    public BigDecimal calculateTotalSalesByStore(Long storeId) {
        // Sin tienda no hay ventas: 0, igual que devuelve la función para una tienda sin ventas
        if (storeId == null) {
            return BigDecimal.ZERO;
        }

        return totalSalesCall.executeFunction(BigDecimal.class, storeId.intValue());
    }
}