import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import './styles.css';

// StrictMode geliştirme ortamında effect'leri bilerek iki kez çalıştırır:
// cleanup fonksiyonu eksik olan effect'leri (ör. iptal edilmeyen polling) erkenden yakalamak için.
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
