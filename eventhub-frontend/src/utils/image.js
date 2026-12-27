import api from '../api/client';

// Pictures uploaded through the app live on the backend. Other links are used as they are.
export function imageSrc(url) {
  if (!url) return '';
  if (url.startsWith('/uploads/')) {
    return `${(api.defaults.baseURL || '').replace(/\/$/, '')}${url}`;
  }
  return url;
}