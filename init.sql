-- ===========================================
-- Ejecutar este SQL en Supabase SQL Editor
-- ===========================================

CREATE TABLE IF NOT EXISTS productos (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    stock INTEGER NOT NULL DEFAULT 0,
    active BOOLEAN DEFAULT true
);

CREATE TABLE IF NOT EXISTS pedidos (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT NOT NULL,
    quantity INTEGER NOT NULL,
    total DECIMAL(10,2) NOT NULL,
    status VARCHAR(20) DEFAULT 'PENDING',
    date TIMESTAMP DEFAULT NOW()
);

-- Datos de prueba
INSERT INTO productos (name, price, stock, active) VALUES
('Laptop HP', 2500.00, 50, true),
('Mouse Logitech', 85.00, 200, true),
('Teclado Mecanico', 150.00, 100, true),
('Monitor 27"', 900.00, 30, true),
('Audifonos Sony', 350.00, 75, true);
