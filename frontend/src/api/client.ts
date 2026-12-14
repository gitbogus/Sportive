import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import type { ApiErrorBody } from '../types';

/** Spring Boot 백엔드 — 개발 중에는 Vite 프록시가 /api 를 localhost:8080 으로 넘긴다. */
export const TOKEN_KEY = 'sportive-access-token';

export const http = axios.create({ baseURL: '/api/v1', timeout: 10_000 });

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY);
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

/** Refresh 실패로 로그인이 풀렸을 때 AuthProvider 에 알린다 */
export const SESSION_EXPIRED_EVENT = 'sportive:session-expired';

/** 토큰 갱신을 시도하지 않는 인증 API */
const AUTH_PATHS = ['/auth/login', '/auth/signup', '/auth/refresh', '/auth/logout'];

type RefreshResult = { token: string | null; expired: boolean };
let refreshing: Promise<RefreshResult> | null = null;

async function requestRefresh(failedToken: string): Promise<RefreshResult> {
  // 다른 탭이 이미 갱신했으면 그 토큰을 쓴다 (같은 Refresh 토큰을 두 번 보내면 재사용으로 보고 전부 폐기되므로)
  const current = localStorage.getItem(TOKEN_KEY);
  if (current && current !== failedToken) return { token: current, expired: false };
  try {
    // Refresh 토큰은 HttpOnly 쿠키로 자동 전송된다
    const res = await axios.post<{ accessToken: string }>('/api/v1/auth/refresh', null, { timeout: 10_000 });
    localStorage.setItem(TOKEN_KEY, res.data.accessToken);
    return { token: res.data.accessToken, expired: false };
  } catch (e) {
    // 401 이면 로그인 만료, 그 밖의 오류(네트워크 등)는 로그인 상태를 건드리지 않는다
    return { token: null, expired: axios.isAxiosError(e) && e.response?.status === 401 };
  }
}

/** 탭 안에서는 한 번만, 여러 탭 사이에서는 차례로 갱신한다 */
function refreshAccessToken(failedToken: string): Promise<RefreshResult> {
  if (!refreshing) {
    const run = () => requestRefresh(failedToken);
    const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined;
    // locks.request 는 콜백이 돌려준 Promise 의 결과로 끝난다
    const started = locks ? (locks.request('sportive-token-refresh', run) as unknown as Promise<RefreshResult>) : run();
    refreshing = started.finally(() => {
      refreshing = null;
    });
  }
  return refreshing!;
}

http.interceptors.response.use(
  (res) => res,
  async (err: AxiosError<ApiErrorBody>) => {
    // MEM-011: Access 토큰이 만료(401)되면 한 번 갱신하고 원래 요청을 다시 보낸다
    const config = err.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined;
    const sent = config?.headers?.Authorization?.toString().replace(/^Bearer /, '');
    if (err.response?.status === 401 && config && !config._retried && sent && !AUTH_PATHS.some((p) => config.url?.startsWith(p))) {
      const result = await refreshAccessToken(sent);
      if (result.token) {
        config._retried = true;
        config.headers.Authorization = `Bearer ${result.token}`;
        return http(config);
      }
      if (result.expired) {
        localStorage.removeItem(TOKEN_KEY);
        window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
      }
    }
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
