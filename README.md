# AadTex Store Persistence Engine (RA2 · Actividad 2)

Motor de persistencia de **AadTex** (tiendas, productos y ventas) desarrollado con **Spring Boot** y **Spring JDBC** sobre **PostgreSQL**. Es la refactorización de la actividad 1 (JDBC puro) para usar `JdbcTemplate`, `RowMapper`, `SimpleJdbcCall` y transacciones declarativas con `@Transactional`.

## Tecnologías

- Java 21 · Maven · Spring Boot 4.1.2
- Spring JDBC (`spring-boot-starter-jdbc`, pool HikariCP)
- PostgreSQL 15 en Docker
- Lombok (`@Builder`, `@RequiredArgsConstructor`) y `record` para el modelo
- JUnit 6 + `@SpringBootTest` (TDD contra una base de datos real)

## Puesta en marcha

1. Levantar la base de datos:
   ```bash
   docker compose -f src/main/resources/docker-compose.yml up -d
   ```
   Crea la BD `aadtex_db` (usuario `aadtex_user`) en `localhost:5432`.
2. Ejecutar los tests (crean el esquema automáticamente al arrancar):
   ```bash
   ./mvnw test        # en Windows: .\mvnw.cmd test
   ```
3. Para empezar de cero: `docker compose -f src/main/resources/docker-compose.yml down -v`.

## Estructura

```
com.ersamu20.aad_ra2_act1
├── model        Store, Product, Sale, SaleDetail (records inmutables)
├── repository   CrudRepository<T, ID> + StoreRepository, ProductRepository, SaleRepository
├── service      StoreService, ProductService, SaleService, SaleException
└── Application
src/main/resources
├── application.yml     datasource + inicialización del esquema
├── schema.sql          tablas + función calcular_total_ventas_tienda
└── docker-compose.yml  PostgreSQL
```

## Base de datos

Tablas: `tienda`, `producto`, `venta` (cabecera) y `detalle_venta` (líneas, clave primaria compuesta).

- Borrar una tienda borra sus ventas, y borrar una venta borra sus líneas (`ON DELETE CASCADE`).
- Un producto con ventas no se puede borrar (`ON DELETE RESTRICT`).
- Función PL/pgSQL `calcular_total_ventas_tienda(p_id_tienda INT)`: total acumulado de ventas de una tienda.

Spring Boot ejecuta `schema.sql` al arrancar (`spring.sql.init`). Como la función usa un bloque `$$ ... $$` con `;` dentro, se define un `separator` distinto de `;` para que no se parta el script.

## De JDBC puro (act1) a Spring JDBC (act2)

| Aspecto | Actividad 1 | Actividad 2 |
|---|---|---|
| Conexiones | `DriverManager` + clase `PostgresqlDriver` | `DataSource` (HikariCP) autoconfigurado |
| Consultas | `PreparedStatement` + `try-with-resources` | `JdbcTemplate` |
| Mapeo de filas | bucle `while (rs.next())` y `mapRow` | `RowMapper` |
| Clave generada | `RETURN_GENERATED_KEYS` | `INSERT ... RETURNING id` |
| Batch | `addBatch` / `executeBatch` | `batchUpdate` |
| Función almacenada | `CallableStatement` + `CAST` | `SimpleJdbcCall.executeFunction` |
| Transacciones | `begin/commit/rollback` manuales con `ThreadLocal` | `@Transactional` |
| Errores | `SQLException` envuelta en `RuntimeException` | `DataAccessException` (no comprobada) |
| Esquema | scripts cargados con `@PostConstruct` | `schema.sql` + `spring.sql.init` |

## Decisiones de diseño

- **`query()` en lugar de `queryForObject()` en `findById`**: `queryForObject` lanza excepción si no hay fila, y el contrato del repositorio es devolver `null`.
- **Validación de nulos** en todos los repositorios: `create` y `update` lanzan `IllegalArgumentException`; `findById` devuelve `null` y `delete` devuelve `false` si el id es `null`.
- **Dinero con `BigDecimal`** (`NUMERIC` en BD) y total de la venta calculado con 2 decimales.
- **`SaleService.processSale`** es transaccional: cabecera + líneas se guardan **todas o ninguna**. Cualquier fallo se traduce a `SaleException` y Spring hace rollback.

## Tests

- `AadTexRepositoriesTest` (5): CRUD de tienda y producto, protección frente a inyección SQL y operaciones de venta.
- `AadTexServicesTest` (5): lógica de servicios, commit de una venta, **rollback** ante fallo de integridad (producto inexistente) y función de totales por tienda.