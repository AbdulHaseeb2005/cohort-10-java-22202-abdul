import axios from 'axios';

/**
 * Single axios instance used by every service module.
 * The Vite dev server proxies /api requests to the Spring Boot backend.
 */
const api = axios.create({
  baseURL: '/api',
  headers: {
    'Content-Type': 'application/json',
  },
});

export default api;
