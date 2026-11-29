package com.clinicnotebook.ai.assistant

import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.PatientInput
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** The language model as the assistant needs it; implemented on-device with LiteRT-LM. */
interface AssistantModel {
    /** Returns the model's raw reply, expected to be one JSON action, for one doctor message. */
    suspend fun decide(message: String, today: LocalDate): String

    /** Streams an answer to [question] grounded in [records]; each element is text to append. */
    fun answer(question: String, records: String): Flow<String>

    /** Forgets the conversation so far. */
    suspend fun reset()
}

data class PatientRef(
    val id: Long,
    val name: String,
    val code: String,
    val age: Int?,
    val gender: Gender,
)

sealed interface CardStatus {
    data object Pending : CardStatus

    data object Saving : CardStatus

    data class Saved(val recordId: Long, val label: String) : CardStatus

    data object OpenedInForm : CardStatus

    data object Dismissed : CardStatus

    data class Failed(val message: String) : CardStatus
}

/** One entry in the assistant conversation. */
sealed interface ChatItem {
    val id: Long

    data class User(override val id: Long, val text: String) : ChatItem

    data class Assistant(override val id: Long, val text: String, val isError: Boolean = false) : ChatItem

    data class PatientCard(
        override val id: Long,
        val draft: PatientInput,
        val possibleDuplicate: PatientRef?,
        val status: CardStatus = CardStatus.Pending,
    ) : ChatItem

    data class ConsultationCard(
        override val id: Long,
        val patient: PatientRef,
        val date: LocalDate,
        val fields: ConsultationFields,
        val problem: String?,
        val status: CardStatus = CardStatus.Pending,
    ) : ChatItem

    data class PatientChoice(
        override val id: Long,
        val prompt: String,
        val options: List<PatientRef>,
        /** When set, offers to create a new patient with this name. */
        val createName: String?,
        val resolved: Boolean = false,
    ) : ChatItem

    data class Answer(
        override val id: Long,
        val text: String,
        val sources: List<ConsultationSummary>,
        val streaming: Boolean,
        val failed: Boolean = false,
    ) : ChatItem
}
