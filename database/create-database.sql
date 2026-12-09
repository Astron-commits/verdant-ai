-- Crea el usuario y la base de datos de VERDANT AI en PostgreSQL.
-- Ejecutar como superusuario (p. ej. desde pgAdmin o: psql -U postgres -f create-database.sql)
-- Cambia la contraseña y usa la misma en DB_PASSWORD del archivo .env.
CREATE USER verdant WITH PASSWORD 'cambiame123';
CREATE DATABASE verdant OWNER verdant ENCODING 'UTF8';
-- Las tablas (sources, species, diseases, pests, analyses y tablas de relación)
-- las crea automáticamente el backend al arrancar (Hibernate) y la base de
-- conocimiento inicial se carga desde backend/src/main/resources/knowledge/*.json.
