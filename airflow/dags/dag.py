from datetime import datetime, timedelta
from airflow import DAG
from airflow.operators.python_operator import PythonOperator
from airflow.hooks.postgres_hook import PostgresHook
import pandas as pd
import logging

# Настройка логирования
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

# Параметры подключения
OLTP_CRM_CONN_ID = 'crm_db'  # CRM-система (источник)
OLTP_TELEMETRY_CONN_ID = 'telemetry_db'  # База телеметрии (источник)
OLAP_CONN_ID = 'olap_db'  # Целевая OLAP-база

default_args = {
    'owner': 'data_engineer',
    'depends_on_past': False,
    'start_date': datetime(2024, 1, 1),
    'email_on_failure': False,
    'email_on_retry': False,
    'retries': 1,
    'retry_delay': timedelta(minutes=5),
}

dag = DAG(
    'reporting_etl_pipeline',
    default_args=default_args,
    description='ETL pipeline: CRM + Telemetry → OLAP → Reporting Mart',
    schedule_interval='0 2 * * *',  # Каждый день в 02:00
    catchup=False,
    tags=['etl', 'reporting', 'prosthesis'],
)

def extract_crm_data(**kwargs):
    hook = PostgresHook(postgres_conn_id=OLTP_CRM_CONN_ID)
    sql = """
        SELECT 
            client_id,
            full_name,
            age,
            gender,
            region,
            registration_date,
            prosthetic_model
        FROM clients
        WHERE updated_at >= %s OR created_at >= %s
    """
    execution_date = kwargs['execution_date']
    start_of_day = execution_date.replace(hour=0, minute=0, second=0, microsecond=0)

    df = hook.get_pandas_df(sql, parameters=[start_of_day, start_of_day])
    if df.empty:
        logger.info("No new CRM data to extract.")
    else:
        # Сохраняем во временный файл или XCom
        temp_path = '/tmp/crm_data.csv'
        df.to_csv(temp_path, index=False)
        kwargs['ti'].xcom_push(key='crm_data_path', value=temp_path)
        logger.info(f"Extracted {len(df)} CRM records.")

extract_crm = PythonOperator(
    task_id='extract_crm_data',
    python_callable=extract_crm_data,
    provide_context=True,
    dag=dag,
)

def extract_telemetry_data(**kwargs):
    hook = PostgresHook(postgres_conn_id=OLTP_TELEMETRY_CONN_ID)
    sql = """
        SELECT 
            device_id,
            client_id,
            timestamp,
            usage_duration_sec,
            steps_count,
            battery_level,
            error_code,
            firmware_version
        FROM telemetry_logs
        WHERE DATE(timestamp) = DATE(%s)
    """
    execution_date = kwargs['execution_date']

    df = hook.get_pandas_df(sql, parameters=[execution_date])
    if df.empty:
        logger.info("No telemetry data for today.")
    else:
        temp_path = '/tmp/telemetry_data.csv'
        df.to_csv(temp_path, index=False)
        kwargs['ti'].xcom_push(key='telemetry_data_path', value=temp_path)
        logger.info(f"Extracted {len(df)} telemetry records.")

extract_telemetry = PythonOperator(
    task_id='extract_telemetry_data',
    python_callable=extract_telemetry_data,
    provide_context=True,
    dag=dag,
)

def transform_and_load_to_olap(**kwargs):
    ti = kwargs['ti']

    # Загружаем данные из XCom
    crm_path = ti.xcom_pull(key='crm_data_path', task_ids='extract_crm_data')
    telemetry_path = ti.xcom_pull(key='telemetry_data_path', task_ids='extract_telemetry_data')

    # Читаем данные
    df_crm = pd.read_csv(crm_path) if crm_path else pd.DataFrame()
    df_telem = pd.read_csv(telemetry_path) if telemetry_path else pd.DataFrame()

    if df_telem.empty:
        logger.warning("No telemetry data to process.")
        return

    # Преобразование временных меток
    df_telem['timestamp'] = pd.to_datetime(df_telem['timestamp'])
    df_telem['date'] = df_telem['timestamp'].dt.date

    # Агрегация телеметрии по клиентам
    telemetry_agg = df_telem.groupby(['client_id', 'date']).agg(
        total_usage=('usage_duration_sec', 'sum'),
        avg_battery=('battery_level', 'mean'),
        steps_total=('steps_count', 'sum'),
        error_count=('error_code', lambda x: x.notna().sum()),
        sessions_count=('device_id', 'count'),
        last_firmware=('firmware_version', 'last')
    ).reset_index()

    # Присоединение данных CRM
    if not df_crm.empty:
        df_final = pd.merge(telemetry_agg, df_crm, on='client_id', how='left')
    else:
        df_final = telemetry_agg
        df_final['full_name'] = None
        df_final['age'] = None
        df_final['gender'] = None
        df_final['region'] = None
        df_final['registration_date'] = None
        df_final['prosthetic_model'] = None

    # Сохранение во временный файл для загрузки
    temp_agg_path = '/tmp/reporting_mart.csv'
    df_final.to_csv(temp_agg_path, index=False)
    ti.xcom_push(key='mart_data_path', value=temp_agg_path)
    logger.info(f"Transformed and prepared {len(df_final)} records for reporting mart.")

transform_load = PythonOperator(
    task_id='transform_and_load_to_olap',
    python_callable=transform_and_load_to_olap,
    provide_context=True,
    dag=dag,
)

def load_reporting_mart(**kwargs):
    ti = kwargs['ti']
    mart_path = ti.xcom_pull(key='mart_data_path', task_ids='transform_and_load_to_olap')

    if not mart_path:
        logger.info("No data to load into reporting mart.")
        return

    df = pd.read_csv(mart_path)

    # Подключение к OLAP
    hook = PostgresHook(postgres_conn_id=OLAP_CONN_ID)
    conn = hook.get_conn()
    cursor = conn.cursor()

    # Создание таблицы (если не существует)
    create_table_query = """
    CREATE TABLE IF NOT EXISTS reporting_mart (
        client_id INTEGER,
        date DATE,
        total_usage INTEGER,
        avg_battery NUMERIC(5,2),
        steps_total INTEGER,
        error_count INTEGER,
        sessions_count INTEGER,
        last_firmware VARCHAR(20),
        full_name VARCHAR(100),
        age INTEGER,
        gender VARCHAR(10),
        region VARCHAR(50),
        registration_date DATE,
        prosthetic_model VARCHAR(50),
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
    );
    CREATE INDEX IF NOT EXISTS idx_reporting_mart_client ON reporting_mart(client_id);
    CREATE INDEX IF NOT EXISTS idx_reporting_mart_date ON reporting_mart(date);
    CREATE INDEX IF NOT EXISTS idx_reporting_mart_client_date ON reporting_mart(client_id, date);
    """
    cursor.execute(create_table_query)
    conn.commit()

    # Очистка старых данных за этот день (если повторный запуск)
    execution_date = kwargs['execution_date']
    target_date = execution_date.strftime('%Y-%m-%d')
    cursor.execute("DELETE FROM reporting_mart WHERE date = %s", [target_date])

    # Вставка новых данных
    insert_query = """
    INSERT INTO reporting_mart (
        client_id, date, total_usage, avg_battery, steps_total, error_count,
        sessions_count, last_firmware, full_name, age, gender, region,
        registration_date, prosthetic_model
    ) VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)
    """

    rows = [
        (
            row.client_id, row.date, row.total_usage, round(row.avg_battery, 2),
            row.steps_total, row.error_count, row.sessions_count, row.last_firmware,
            row.full_name, row.age, row.gender, row.region, row.registration_date,
            row.prosthetic_model
        )
        for _, row in df.iterrows()
    ]

    cursor.executemany(insert_query, rows)
    conn.commit()
    cursor.close()
    conn.close()

    logger.info(f"Loaded {len(rows)} records into reporting_mart for {target_date}.")

load_mart = PythonOperator(
    task_id='load_reporting_mart',
    python_callable=load_reporting_mart,
    provide_context=True,
    dag=dag,
)

# Определение порядка выполнения задач
extract_crm >> transform_load
extract_telemetry >> transform_load
transform_load >> load_mart