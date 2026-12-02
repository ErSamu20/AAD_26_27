-- Esquema de AadTex Store Persistence Engine.
-- Spring Boot lo ejecuta al arrancar (spring.sql.init). Todas las sentencias son idempotentes
-- (IF NOT EXISTS / OR REPLACE), así que se puede ejecutar varias veces sin error.

-- Tiendas de la multinacional
CREATE TABLE IF NOT EXISTS tienda (
                                      id_tienda SERIAL PRIMARY KEY,
                                      codigo    VARCHAR(50)  UNIQUE NOT NULL,
    nombre    VARCHAR(100) NOT NULL,
    pais      VARCHAR(50)  NOT NULL,
    region    VARCHAR(50)  NOT NULL
    );

-- Catálogo de productos
CREATE TABLE IF NOT EXISTS producto (
                                        id_producto SERIAL PRIMARY KEY,
                                        sku         VARCHAR(40)    UNIQUE NOT NULL,
    nombre      VARCHAR(100)   NOT NULL,
    precio      NUMERIC(10, 2) NOT NULL CHECK (precio > 0)
    );

-- Cabecera de cada venta. Si se borra la tienda, se borran sus ventas.
CREATE TABLE IF NOT EXISTS venta (
                                     id_venta    SERIAL PRIMARY KEY,
                                     id_tienda   INT            NOT NULL REFERENCES tienda (id_tienda) ON DELETE CASCADE,
    fecha_venta TIMESTAMP      DEFAULT CURRENT_TIMESTAMP,
    total       NUMERIC(12, 2) NOT NULL CHECK (total >= 0)
    );

-- Líneas de cada venta. Si se borra la venta, se borran sus líneas;
-- un producto con ventas no se puede borrar (RESTRICT).
CREATE TABLE IF NOT EXISTS detalle_venta (
                                             id_venta        INT            NOT NULL REFERENCES venta (id_venta) ON DELETE CASCADE,
    id_producto     INT            NOT NULL REFERENCES producto (id_producto) ON DELETE RESTRICT,
    cantidad        INT            NOT NULL CHECK (cantidad > 0),
    precio_unitario NUMERIC(10, 2) NOT NULL CHECK (precio_unitario > 0),
    PRIMARY KEY (id_venta, id_producto)
    );

-- Función almacenada: total acumulado de ventas de una tienda (0.00 si no tiene ventas).
-- El cuerpo va entre $$ ... $$; por eso application.yml define un separator distinto de ";".
CREATE OR REPLACE FUNCTION calcular_total_ventas_tienda(p_id_tienda INT)
RETURNS NUMERIC AS $$
DECLARE
v_total NUMERIC(12, 2);
BEGIN
SELECT COALESCE(SUM(total), 0.00)
INTO v_total
FROM venta
WHERE id_tienda = p_id_tienda;

RETURN v_total;
END;
$$ LANGUAGE plpgsql;