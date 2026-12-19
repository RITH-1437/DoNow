export type UUID = string
export type IsoInstant = string
export type UserRole = 'USER'

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface FieldError {
  field: string
  message: string
}

export interface ApiError {
  timestamp: string
  status: number
  error: string
  message: string
  path: string
  fieldErrors?: FieldError[]
}

export interface TokenPair {
  accessToken: string
  refreshToken: string
  tokenType: 'Bearer'
  expiresIn: number
  refreshExpiresIn: number
}

export interface AuthUser {
  id: UUID
  email: string
  displayName: string
  role: UserRole
}

export interface AuthResponse extends TokenPair {
  user: AuthUser
}

export interface AuthAccount {
  id: UUID
  email: string
  role: UserRole
  createdAt: IsoInstant
  lastLoginAt: IsoInstant | null
}

export interface UserProfile {
  id: UUID
  email: string
  displayName: string
  avatarUrl: string | null
  bio: string | null
  timezone: string
  role: UserRole
  createdAt: IsoInstant
  updatedAt: IsoInstant
}

export interface UserSummary {
  id: UUID
  displayName: string
  avatarUrl: string | null
  bio: string | null
}

export interface RegisterRequest {
  email: string
  password: string
  displayName: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface GoogleLoginRequest {
  idToken: string
}

export interface RefreshRequest {
  refreshToken: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

export interface UpdateProfileRequest {
  displayName?: string
  avatarUrl?: string
  bio?: string
  timezone?: string
}
