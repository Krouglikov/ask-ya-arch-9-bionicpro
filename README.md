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

После внедрении фичи о получении пользовательской отчётности нагрузка на базу данных отчётности существенно возросла.
Пользователи стали часто запрашивать свои отчёты. Но поскольку данные обновляются с помощью ETL-процесса по расписанию,
на эти запросы пользователи получают одинаковые отчёты.
Ваша задача — во-первых, снизить нагрузку на OLAP-базу, исключив необходимость повторных запросов для уже сформированных
отчётов, а во-вторых, разработать механизм, который будет сохранять отчёты по пользователям в объектное хранилище S3 и
раздавать их через CDN.
Что нужно сделать
Добавьте в API-сервис реализацию записи сформированных отчётов в объектное хранилище, поддерживающее S3 API (Ceph,
Minio). Конфигурация развёртывания Minio находится в репозитории спринта.
При запросе отчёта сервис сначала проверяет наличие отчёта в S3. Если он там есть, то отдаёт ссылку на CDN. Если же
отчёт не обнаружен, сервис должен его сгенерировать, положить в S3 и отдать ссылку на CDN в ответе. Для эмуляции CDN
необходимо поднять и настроить Nginx как reverse proxy c включённым кешированием статических файлов.
Продумать механизм обновления кеша в CDN и структуру хранения отчётов в S3 для быстрого доступа.