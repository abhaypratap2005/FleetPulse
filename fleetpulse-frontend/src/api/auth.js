import { apiClient, clearTokens, setTokens } from './client';

export async function login(email, password) {
  const { data } = await apiClient.post('/api/v1/auth/login', {
    email,
    password,
  });
  setTokens(data);
  return data;
}

export async function register(email, password, fullName) {
  const { data } = await apiClient.post('/api/v1/auth/register', {
    email,
    password,
    fullName,
  });
  return data;
}

export async function fetchMe() {
  const { data } = await apiClient.get('/api/v1/users/me');
  return data;
}

export async function logout() {
  try {
    await apiClient.post('/api/v1/auth/logout');
  } finally {
    clearTokens();
  }
}
