import axios from 'axios';

const api = axios.create({
  baseURL: 'http://localhost:8081/api',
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