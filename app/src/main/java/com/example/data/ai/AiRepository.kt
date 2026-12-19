package com.example.data.ai

import com.example.model.VoiceLanguage

/**
 * Single AI interface for Google AI Studio / Gemini capabilities.
 * Because Firebase setup was declined, all calls route to PlaceholderAiRepository
 * which returns clearly labeled sample responses without calling any Gemini REST API
 * or embedding a Gemini API key.
 */
interface AiRepository {
    val isFirebaseAiAvailable: Boolean
    suspend fun enhanceScriptForSpeech(text: String, language: VoiceLanguage): AiResult
    suspend fun describeGeminiVoicePreview(voiceName: String, text: String, language: VoiceLanguage): AiResult
}

data class AiResult(
    val text: String,
    val isPlaceholder: Boolean,
    val notice: String
)

class PlaceholderAiRepository : AiRepository {
    override val isFirebaseAiAvailable: Boolean = false

    override suspend fun enhanceScriptForSpeech(text: String, language: VoiceLanguage): AiResult {
        val cleaned = text.trim().ifBlank { language.sampleText }
        return AiResult(
            text = "[Sample Preview — Requires Firebase] $cleaned",
            isPlaceholder = true,
            notice = "Gemini AI script enhancement requires Firebase AI Logic. Enable Firebase to connect live Gemini models."
        )
    }

    override suspend fun describeGeminiVoicePreview(
        voiceName: String,
        text: String,
        language: VoiceLanguage
    ): AiResult {
        return AiResult(
            text = "[Placeholder — Requires Firebase] Selected Google AI Voice '$voiceName' (${language.displayName}). Audio synthesis used local on-device TTS as a real playable preview.",
            isPlaceholder = true,
            notice = "Cloud Gemini voice generation requires Firebase AI Logic. Falling back to clearly labeled placeholder metadata + playable local TTS audio."
        )
    }
}
