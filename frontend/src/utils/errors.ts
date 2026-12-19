import axios from 'axios'
import type { ApiError, FieldError } from '@/types/api'

export function toApiError(error: unknown): ApiError {
  if (axios.isAxiosError<ApiError>(error) && error.response?.data?.message) {
    return error.response.data
  }
  if (axios.isAxiosError(error)) {
    return {
      timestamp: new Date().toISOString(),
      status: error.response?.status ?? 0,
      error: 'Request failed',
      message: error.response
        ? 'The request could not be completed.'
        : 'Unable to reach the server. Please check your connection and try again.',
      path: error.config?.url ?? '',
    }
  }
  return {
    timestamp: new Date().toISOString(),
    status: 0,
    error: 'Unexpected error',
    message: error instanceof Error ? error.message : 'Something went wrong.',
    path: '',
  }
}

export function fieldErrorsToRecord(apiError: ApiError): Record<string, string> {
  return (apiError.fieldErrors ?? []).reduce<Record<string, string>>(
    (accumulator: Record<string, string>, item: FieldError) => {
      accumulator[item.field] = item.message
      return accumulator
    },
    {},
  )
}

export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
