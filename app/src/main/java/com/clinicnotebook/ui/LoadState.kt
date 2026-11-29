package com.clinicnotebook.ui

/** State of a single record loaded from the database. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data object NotFound : LoadState<Nothing>

    data class Loaded<T>(val value: T) : LoadState<T>
}
