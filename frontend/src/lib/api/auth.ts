import { apiRequest } from "@/lib/api/client";

export interface User {
  id: string;
  email: string;
  username: string;
}

export interface AuthResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: User;
}

export interface RegisterInput {
  email: string;
  username: string;
  password: string;
}

export interface LoginInput {
  email: string;
  password: string;
}

const authCall = { auth: false, credentials: true } as const;

export const authApi = {
  register: (input: RegisterInput) =>
    apiRequest<AuthResponse>("/auth/register", { method: "POST", body: input, ...authCall }),
  login: (input: LoginInput) =>
    apiRequest<AuthResponse>("/auth/login", { method: "POST", body: input, ...authCall }),
  refresh: () => apiRequest<AuthResponse>("/auth/refresh", { method: "POST", ...authCall }),
  logout: () => apiRequest<null>("/auth/logout", { method: "POST", ...authCall }),
};
