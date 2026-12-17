import axios from 'axios';

export const TOKEN_STORAGE_KEY = 'sf_auth_token';
export const USER_STORAGE_KEY = 'sf_auth_user';

const rawBaseUrl = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8083/api').replace(/\/+$/, '');
const baseEndsWithApi = rawBaseUrl.endsWith('/api');

const axiosClient = axios.create({
  baseURL: rawBaseUrl,
  headers: {
    'Content-Type': 'application/json',
  },
});

axiosClient.interceptors.request.use((config) => {
  if (baseEndsWithApi && typeof config.url === 'string' && config.url.startsWith('/api/')) {
    config.url = config.url.slice(4);
  }
  const token = localStorage.getItem(TOKEN_STORAGE_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

axiosClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem(TOKEN_STORAGE_KEY);
      localStorage.removeItem(USER_STORAGE_KEY);
      if (window.location.pathname !== '/login') {
        window.location.assign('/login');
      }
    }
    return Promise.reject(error);
  }
);

export default axiosClient;
