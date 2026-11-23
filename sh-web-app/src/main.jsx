import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import App from './App';
import { AuthProvider } from './auth/AuthContext';
import { currentLanguage } from './i18n';
import { I18nProvider } from './i18n/I18nProvider';
import './index.css';
import { applyTheme, storedTheme, systemTheme } from './utils/theme';

// Before the first paint, so a dark page does not flash white.
applyTheme(storedTheme() ?? systemTheme());
document.documentElement.lang = currentLanguage();

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <I18nProvider>
      {/* BASE_URL is /smart-health/ in the cluster build and / in development. */}
      <BrowserRouter basename={import.meta.env.BASE_URL.replace(/\/$/, '') || '/'}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </BrowserRouter>
    </I18nProvider>
  </StrictMode>,
);
