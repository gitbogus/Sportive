import axios, { AxiosError } from 'axios';
import type { ApiErrorBody } from '../types';

/** Spring Boot 백엔드 — 개발 중에는 Vite 프록시가 /api 를 localhost:8080 으로 넘긴다. */
export const TOKEN_KEY = 'sportive-access-token';

export const http = axios.create({ baseURL: '/api/v1', timeout: 10_000 });

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

http.interceptors.response.use(
  (res) => res,
  (err: AxiosError<ApiErrorBody>) => {
    const body = err.response?.data;
    if (body?.code) throw new ApiError(body.code, body.message, body.status, body.errors);
    throw new ApiError('NETWORK_ERROR', '서버와 통신할 수 없습니다. 잠시 후 다시 시도해 주세요.', 0);
  },
);

export class ApiError extends Error {
  code: string;
  status: number;
  errors?: { field: string; reason: string }[];

  constructor(code: string, message: string, status: number, errors?: { field: string; reason: string }[]) {
    super(message);
    this.code = code;
    this.status = status;
    this.errors = errors;
  }
}

export const isApiError = (e: unknown): e is ApiError => e instanceof ApiError;

export const errorMessage = (e: unknown) =>
  isApiError(e) ? e.message : '알 수 없는 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.';
