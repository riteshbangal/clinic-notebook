package com.clinicnotebook.ai.llm

import com.clinicnotebook.ai.assistant.AssistantModel
import com.clinicnotebook.ai.assistant.AssistantPrompts
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/**
 * [AssistantModel] backed by Gemma running in LiteRT-LM on the phone.
 *
 * - One long-lived chat conversation turns doctor messages into JSON actions, so follow-ups
 *   ("and before that?") have context. Output is constrained to [AssistantPrompts.ACTION_SCHEMA]
 *   when the runtime supports it; otherwise the prompt asks for JSON and the parser is lenient.
 * - Answers and transcriptions use short-lived conversations, so they don't fill the chat context.
 */
class LiteRtAssistantModel(private val ai: AiEngine) : AssistantModel {

    // Only touched while holding the engine lock (inside ai.withEngine / ai.locked).
    private var chat: Conversation? = null
    private var chatOwner: Engine? = null
    private var constrained = true

    override suspend fun decide(message: String, today: LocalDate): String = ai.withEngine { engine ->
        var conversation = chatFor(engine)
        if (conversation.getTokenCount() > RESET_AT_TOKENS) {
            closeChat()
            conversation = chatFor(engine)
        }
        try {
            send(conversation, message, today)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!constrained) throw e
            // Constrained decoding may be unsupported on this build or device: retry without it.
            constrained = false
            closeChat()
            send(chatFor(engine), message, today)
        }
    }

    override fun answer(question: String, records: String): Flow<String> = ai.engineFlow { engine ->
        flow {
            val conversation = engine.createConversation(
                ConversationConfig(samplerConfig = ANSWER_SAMPLER, extraContext = NO_THINKING),
            )
            var finished = false
            try {
                conversation.sendMessageAsync(
                    AssistantPrompts.answerPrompt(question, records),
                    maxOutputToken = ANSWER_MAX_TOKENS,
                ).collect { emit(it.toString()) }
                finished = true
            } finally {
                if (!finished) runCatching { conversation.cancelProcess() }
                runCatching { conversation.close() }
            }
        }
    }

    /** Speech to text with Gemma's audio input. [wav] is 16 kHz mono 16-bit WAV. */
    suspend fun transcribe(wav: ByteArray): String = ai.withEngine { engine ->
        check(ai.audioEnabled) { "Voice input is not available with the current AI setup" }
        val conversation = engine.createConversation(
            ConversationConfig(samplerConfig = TRANSCRIBE_SAMPLER, extraContext = NO_THINKING),
        )
        try {
            conversation.sendMessage(
                Contents.of(Content.AudioBytes(wav), Content.Text(AssistantPrompts.TRANSCRIBE_PROMPT)),
                maxOutputToken = TRANSCRIBE_MAX_TOKENS,
            ).toString().trim()
        } finally {
            runCatching { conversation.close() }
        }
    }

    override suspend fun reset() {
        ai.locked { closeChat() }
    }

    /** Closes the conversation and unloads the model. */
    suspend fun release() {
        ai.locked { closeChat() }
        ai.close()
    }

    private fun send(conversation: Conversation, message: String, today: LocalDate): String {
        val reply = if (constrained) {
            conversation.sendMessage(
                AssistantPrompts.userTurn(message, today),
                maxOutputToken = DECIDE_MAX_TOKENS,
                responseFormat = ResponseFormat.json(AssistantPrompts.ACTION_SCHEMA),
            )
        } else {
            conversation.sendMessage(
                AssistantPrompts.userTurnWithoutSchema(message, today),
                maxOutputToken = DECIDE_MAX_TOKENS,
            )
        }
        return reply.toString()
    }

    private fun chatFor(engine: Engine): Conversation {
        val existing = chat
        if (existing != null && chatOwner === engine && existing.isAlive) return existing
        closeChat()
        val config = ConversationConfig(
            systemInstruction = Contents.of(AssistantPrompts.SYSTEM_INSTRUCTION),
            samplerConfig = DECIDE_SAMPLER,
            extraContext = NO_THINKING,
            enableResponseFormat = constrained,
        )
        val created = try {
            engine.createConversation(config)
        } catch (e: Exception) {
            if (!constrained) throw e
            constrained = false
            engine.createConversation(config.copy(enableResponseFormat = false))
        }
        chat = created
        chatOwner = engine
        return created
    }

    private fun closeChat() {
        chat?.let { runCatching { it.close() } }
        chat = null
        chatOwner = null
    }

    private companion object {
        val NO_THINKING: Map<String, Any> = mapOf("enable_thinking" to false)
        val DECIDE_SAMPLER = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2)
        val ANSWER_SAMPLER = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.3)
        val TRANSCRIBE_SAMPLER = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0)

        /** Caps replies so a constrained reply can't run until the context is full. */
        const val DECIDE_MAX_TOKENS = 700
        const val ANSWER_MAX_TOKENS = 350
        const val TRANSCRIBE_MAX_TOKENS = 400

        /** Start a fresh chat before the history approaches [AiEngine.MAX_CONTEXT_TOKENS]. */
        const val RESET_AT_TOKENS = 2800
    }
}
