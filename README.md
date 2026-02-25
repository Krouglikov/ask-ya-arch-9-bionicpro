# Задание 1. Повышение безопасности системы

## Задача 1. Архитектурное решение и диаграмма C4 для управления учётными данными пользователя

```markdown
Решение должно учитывать и обеспечивать следующие аспекты:

- Унификацию доступа в системе BionicPRO. Это будет осуществляться через запрос данных учётных записей из внешнего
  источника, который расположен в стране представительства компании. Принципы локального хранения персональной и
  медицинской информации не должны быть нарушены.
- Безопасную схему работы с access- и refresh-токенами, которая исключает передачу фронтенду токенов, которые были
  получены от IdP.
- Возможность поддержки аутентификации пользователей через различные внешние удостоверяющие службы, действующие в разных
  странах.
```

[Диаграмма C4](Tasks/Task1/BionicPRO_C4_model.drawio.xml)

![BionicPRO_C4_model.drawio.png](Tasks/Task1/BionicPRO_C4_model.drawio.png)

## Задача 2. Улучшить безопасность существующего приложения, заменив Code Grant на PKCE.

```typescript
const App: React.FC = () => {
  // Включение PKCE: важно указать pkceMethod при инициализации
  return (
    <ReactKeycloakProvider
      authClient={keycloak}
      initOptions={{
        onLoad: 'login-required',
        pkceMethod: 'S256', // включает PKCE с SHA-256
      }}
    >
      <div className="App">
        <ReportPage />
      </div>
    </ReactKeycloakProvider>
  );
};
```

Фронтенд посылает `code-challenge` с запросом на авторизацию:

![auth-request.PNG](Tasks/Task1/images/auth-request.PNG)

На сервере `Keycloak` настроен PKCE:

![pkce-settings.PNG](Tasks/Task1/images/pkce-settings.PNG)

## Задача 3. Обеспечить безопасное получение и хранение access-и refresh-токенов

Запрос на доступ, получение токенов, возврат сессии на
фронтенд: [AuthController.kt](bionicpro-auth/src/main/java/ask/example/yandex/architecture/sprint9/bionicpro/auth/api/AuthController.kt)

Шифрование и хранение токенов в привязке к
сессии: [TokenStore.kt](bionicpro-auth/src/main/java/ask/example/yandex/architecture/sprint9/bionicpro/auth/TokenStore.kt)

Время жизни сессии `auth.session.timeout`: [application.yaml](bionicpro-auth/src/main/resources/application.yaml)

Обновление токена и ротация
сессий:  [AuthController.kt](bionicpro-auth/src/main/java/ask/example/yandex/architecture/sprint9/bionicpro/auth/api/AuthController.kt)

Настройки Keycloak:

![refresh-on.PNG](Tasks/Task1/images/refresh-on.PNG)

![token-expires.PNG](Tasks/Task1/images/token-expires.PNG)

## Задача 4. Добавить LDAP для возможности получения данных о пользователях представительства BionicPRO в другой стране

OpenLDAP подключен:

![openldap-keycloak.png](Tasks/Task1/images/openldap-keycloak.png)

Маппинг пользователей внесен в [realm-export.json](keycloak/realm-export.json)

## Задача 5. Настройка MFA

OTP (One-Time-Password) сделан обязательным:

![OTP-required.PNG](Tasks/Task1/images/OTP-required.PNG)

Экспортированный из Keyclok файл конфигурации:

[keycloak-results-export.json](keycloak/keycloak-results-export.json)

## Задача 6. Добавить OAuth 2.0 от Яндекс ID

Настроен провайдер в Keycloak:

![yandex-configured.PNG](Tasks/Task1/images/yandex-configured.PNG)

# Задание 2. Разработка сервиса отчётов

## Задача 1. Архитектура решения для подготовки и получения отчётов

Архитектура взаимодействия представлена на [диаграмме](Tasks/Task2/BionicPRO_C4_model.drawio.xml)

![BionicPRO_C4_model.drawio.png](Tasks/Task2/BionicPRO_C4_model.drawio.png)

## Задача 2. Разработка Airflow DAG и настройка на запуск по расписанию

Файлы для реализации ETL на Apache Airflow размещены в [/airflow](airflow)

## Задачи 3, 4. Разработка бэкенд-части приложения для API. Реализовать ограничение доступа к эндпоинту отчётности.

Реализация бэкэнд находится в [bionicpro-auth](bionicpro-auth)

# Задание 3. Снижение нагрузки на базу данных

Реализация бэкэнд находится в [bionicpro-auth](bionicpro-auth)

Добавлен файл конфигурации Nginx с настройками reverse proxy: [nginx-cdn.conf](nginx/nginx-cdn.conf)

# Задание 4. Повышение оперативности и стабильности работы CRM

Файл конфигурации debezium-connector захвата данных из БД
CRM: [debezium-connector.json](debezium/debezium-connector.json)

Скрипты приёма данных через механизм KafkaEngine и код создания MaterializedView для витрины в Clickhouse:

* [init_clickhouse.sql](clickhouse/init_clickhouse.sql)
* [clickhouse-matview.sql](clickhouse/clickhouse-matview.sql)

