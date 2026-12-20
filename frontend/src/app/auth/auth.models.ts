export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
}

export interface PlayerProfile {
  id: string;
  username: string;
  email: string;
  role: 'PLAYER' | 'ADMIN';
  createdAt: string;
  xp: number;
  level: number;
  currentStreak: number;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
}
