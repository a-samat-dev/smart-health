import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import App from './App';
import { AuthProvider } from './auth/AuthContext';
import './index.css';
import { applyTheme, storedTheme, systemTheme } from './utils/theme';

// Before the first paint, so a dark page does not flash white.
applyTheme(storedTheme() ?? systemTheme());

createRoot(document.getElementById('root')).render(
  <StrictMode>
    {/* BASE_URL is /smart-health/ in the cluster build and / in development. */}
    <BrowserRouter basename={import.meta.env.BASE_URL.replace(/\/$/, '') || '/'}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>,
);
