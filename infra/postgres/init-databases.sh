#!/bin/bash
# Postgres container'ı İLK kez (boş volume ile) açılırken /docker-entrypoint-initdb.d/
# altındaki bu script'i çalıştırır.
#
# "Database per service": her servisin kendi veritabanı ve kendi kullanıcısı var.
# order-service, inventory_db'ye erişemez; servisler birbirinin tablosuna dokunamaz,
# sadece API veya olaylar üzerinden konuşur. Burada maliyet için tek Postgres sunucusu
# kullanıyoruz; production'da genelde ayrı instance'lar olur.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-EOSQL
    CREATE USER orders_user WITH PASSWORD '${ORDERS_DB_PASSWORD}';
    CREATE DATABASE orders_db OWNER orders_user;

    CREATE USER inventory_user WITH PASSWORD '${INVENTORY_DB_PASSWORD}';
    CREATE DATABASE inventory_db OWNER inventory_user;

    REVOKE ALL ON DATABASE orders_db FROM PUBLIC;
    REVOKE ALL ON DATABASE inventory_db FROM PUBLIC;
EOSQL
