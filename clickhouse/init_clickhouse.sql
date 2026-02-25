-- 1. Таблица-приёмник из Kafka (CDC из PostgreSQL)
CREATE TABLE IF NOT EXISTS crm_customers_kafka (
    id              UInt32,
    name            String,
    email           String,
    age             UInt8,
    gender          String,
    country         String,
    address         String,
    phone           String,
    registration_date DateTime,
    prosthetic_model String,
    firmware_version String
) ENGINE = Kafka
SETTINGS
    kafka_broker_list = 'kafka:9092',
    kafka_topic_list = 'cdc.crm.public.customers',
    kafka_group_name = 'clickhouse_group',
    kafka_format = 'JSONEachRow';

-- 1. Таблица-хранилище: сохраняет данные из Kafka
CREATE TABLE IF NOT EXISTS crm_customers_real (
    id              UInt32,
    name            String,
    email           String,
    age             UInt8,
    gender          String,
    country         String,
    address         String,
    phone           String,
    registration_date DateTime,
    prosthetic_model String,
    firmware_version String
) ENGINE = MergeTree()
ORDER BY id;

-- 2. Целевая таблица для хранения сырых данных датчиков
CREATE TABLE IF NOT EXISTS emg_sensor_data (
    user_id             UInt32,
    prosthesis_type     String,
    muscle_group        String,
    signal_frequency    UInt32,
    signal_duration     UInt32,
    signal_amplitude    Decimal(5,2),
    signal_time         DateTime,
    battery_level       UInt8,
    steps_count         UInt32,
    error_flag          UInt8,
    session_id          UUID
) ENGINE = MergeTree()
ORDER BY (user_id, signal_time);

-- 3. Финальная витрина — агрегированные данные по клиентам и использованию протеза
CREATE TABLE IF NOT EXISTS reporting_mart (
    client_id           UInt32,
    date                Date,
    full_name           String,
    age                 UInt8,
    gender              String,
    region              String,
    prosthetic_model    String,
    last_firmware       String,
    total_usage_seconds UInt32 DEFAULT 0,
    average_battery     UInt8 DEFAULT 0,
    total_steps         UInt32 DEFAULT 0,
    error_count         UInt32 DEFAULT 0,
    session_count       UInt32 DEFAULT 0
) ENGINE = MergeTree()
PARTITION BY toYYYYMM(date)
ORDER BY (date, client_id);