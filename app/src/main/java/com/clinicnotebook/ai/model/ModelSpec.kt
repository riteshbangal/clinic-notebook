package com.clinicnotebook.ai.model

/**
 * The on-device model the assistant uses. Pinned to an exact Hugging Face commit so every install
 * downloads the same, tested file (the one Google's AI Edge Gallery app uses).
 */
data class ModelSpec(
    val displayName: String,
    val repo: String,
    val commit: String,
    val fileName: String,
    val sizeBytes: Long,
    /** Google's recommended minimum device RAM for this model. */
    val recommendedRamGb: Int,
) {
    val downloadUrl: String get() = "https://huggingface.co/$repo/resolve/$commit/$fileName?download=true"

    val sizeLabel: String get() = String.format(java.util.Locale.ROOT, "%.1f GB", sizeBytes / 1_000_000_000.0)

    companion object {
        /** Gemma 4 E2B (Apache 2.0), text + audio input. */
        val GEMMA_4_E2B = ModelSpec(
            displayName = "Gemma 4 E2B",
            repo = "litert-community/gemma-4-E2B-it-litert-lm",
            commit = "6e5c4f1e395deb959c494953478fa5cec4b8008f",
            fileName = "gemma-4-E2B-it.litertlm",
            sizeBytes = 2_588_147_712L,
            recommendedRamGb = 8,
        )
    }
}
