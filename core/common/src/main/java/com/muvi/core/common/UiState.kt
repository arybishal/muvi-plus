package com.muvi.core.common

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Empty(val message: String = "") : UiState<Nothing>
    data class Error(val message: String, val canRetry: Boolean = true) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
}

sealed interface AppResult<out T> {
    data class Ok<T>(val value: T) : AppResult<T>
    data class Err(val message: String, val cause: Throwable? = null) : AppResult<Nothing>
}
