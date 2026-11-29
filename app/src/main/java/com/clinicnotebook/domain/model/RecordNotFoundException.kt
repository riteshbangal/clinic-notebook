package com.clinicnotebook.domain.model

/** Thrown when a record being updated was deleted in the meantime. */
class RecordNotFoundException(message: String) : IllegalStateException(message)
