import axios from 'axios';

const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api';

const api = axios.create({
  baseURL: apiBaseUrl,
  withCredentials: true,           // send cookies with every request
});

// Response interceptor for handling auth errors
api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401 || error.response?.status === 403) {
      console.error('Auth error:', error.response?.data);
      error.response.data = {
        message: error.response?.data?.message || error.response?.data?.error || 'Authentication failed. Please login again.',
      };
    }
    return Promise.reject(error);
  }
);

export default api;