-- 4. Материализованное представление: автоматически обновляет витрину при поступлении новых данных
CREATE MATERIALIZED VIEW IF NOT EXISTS mv_emg_aggregated TO reporting_mart
AS SELECT
    c.id AS client_id,
    toDate(s.signal_time) AS date,
    c.name AS full_name,
    c.age AS age,
    c.gender AS gender,
    c.country AS region,
    c.prosthetic_model AS prosthetic_model,
    c.firmware_version AS last_firmware,
    SUM(s.signal_duration) AS total_usage_seconds,
    AVG(s.battery_level) AS average_battery,
    SUM(s.steps_count) AS total_steps,
    COUNTIF(s.error_flag = 1) AS error_count,
    COUNT(DISTINCT s.session_id) AS session_count
FROM crm_customers_real c
INNER JOIN emg_sensor_data s ON c.id = s.user_id
GROUP BY
    c.id,
    full_name,
    age,
    gender,
    region,
    prosthetic_model,
    last_firmware,
    date;