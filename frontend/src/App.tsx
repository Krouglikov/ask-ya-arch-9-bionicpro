import React, { useState, useEffect } from 'react';
import ReportPage from './components/ReportPage';

// Основной компонент приложения — точка входа в интерфейс
const App: React.FC = () => {
  // Состояние для отслеживания, авторизован ли пользователь
  // null — пока не проверили, true — авторизован, false — не авторизован
  const [isAuthenticated, setIsAuthenticated] = useState<boolean | null>(null);
  const API_URL = 'http://localhost:9090'; // process.env.REACT_APP_API_URL || 'http://localhost:9090';

  // useEffect — выполняет код один раз при загрузке страницы (аналог "стартового скрипта")
  useEffect(() => {
    const redirectLogin = () => {
      window.location.href = `${API_URL}/my-login`;
    };

    const checkAuth = async () => {
      try {
        const response = await fetch(`${API_URL}/api/auth/status`, {
          method: 'GET',
          credentials: 'include', // важно: позволяет браузеру отправлять куки (например, сессию)
        });

        // Если сервер ответил "ок" (статус 200-299), значит пользователь авторизован
        if (response.ok) {
          setIsAuthenticated(true);
        } else {
          redirectLogin();
        }
      } catch (error) {
        // Если произошла ошибка (например, сервер недоступен)
        console.error('Authentication check failed:', error);
        redirectLogin();
      }
    };

    // Запускаем проверку аутентификации при старте приложения
    checkAuth();
  }, [API_URL]);

  // Пока идёт проверка — показываем "Загрузка..."
  if (isAuthenticated === null) {
    return <div>Загрузка...</div>;
  }

  // Если пользователь не авторизован, ничего не показываем — уже перешли на /login
  if (!isAuthenticated) {
    return null;
  }

  // Если всё в порядке — отображаем основную страницу отчётов
  return (
    <div className="App">
      <ReportPage />
    </div>
  );
};

export default App;