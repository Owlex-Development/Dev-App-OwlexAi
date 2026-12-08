package com.owlex.ai.models

/** An offline model that can be downloaded and run on the phone (GGUF, 4-bit). */
data class OfflineModel(
    val id: String,
    val name: String,
    val maker: String,
    val description: String,
    val supports: List<String>,
    val parameters: String,
    val contextTokens: String,
    val quantization: String,
    val sizeBytes: Long,
    val license: String,
    val url: String
) {
    val fileName: String get() = url.substringAfterLast('/')
}

/**
 * Small instruction models that fit in a phone's memory, smallest first. All are public
 * Hugging Face files (no account needed) and the server allows resuming (HTTP ranges).
 */
object ModelCatalog {
    val models = listOf(
        OfflineModel(
            id = "qwen2.5-0.5b",
            name = "Qwen2.5 0.5B Instruct",
            maker = "Alibaba Qwen",
            description = "The lightest model here. Quick answers on any phone; good for short questions and simple tasks.",
            supports = listOf("Chat", "Arabic", "29+ languages"),
            parameters = "0.5B",
            contextTokens = "32K",
            quantization = "Q4_K_M",
            sizeBytes = 491_400_032L,
            license = "Apache 2.0",
            url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"
        ),
        OfflineModel(
            id = "llama3.2-1b",
            name = "Llama 3.2 1B Instruct",
            maker = "Meta",
            description = "Small and fast, with a very long memory for its size. Good for summaries and everyday chat.",
            supports = listOf("Chat", "Summaries", "8 languages"),
            parameters = "1.2B",
            contextTokens = "128K",
            quantization = "Q4_K_M",
            sizeBytes = 807_694_464L,
            license = "Llama 3.2 Community",
            url = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf"
        ),
        OfflineModel(
            id = "gemma3-1b",
            name = "Gemma 3 1B Instruct",
            maker = "Google",
            description = "Google's smallest Gemma 3. Clear, well-behaved answers in many languages.",
            supports = listOf("Chat", "Arabic", "140+ languages"),
            parameters = "1B",
            contextTokens = "32K",
            quantization = "Q4_K_M",
            sizeBytes = 806_058_272L,
            license = "Gemma Terms",
            url = "https://huggingface.co/unsloth/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf"
        ),
        OfflineModel(
            id = "smollm2-1.7b",
            name = "SmolLM2 1.7B Instruct",
            maker = "Hugging Face",
            description = "Built to run on devices. Strong at English reasoning and rewriting for its size.",
            supports = listOf("Chat", "Rewriting", "English"),
            parameters = "1.7B",
            contextTokens = "8K",
            quantization = "Q4_K_M",
            sizeBytes = 1_055_609_536L,
            license = "Apache 2.0",
            url = "https://huggingface.co/HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF/resolve/main/smollm2-1.7b-instruct-q4_k_m.gguf"
        ),
        OfflineModel(
            id = "qwen2.5-1.5b",
            name = "Qwen2.5 1.5B Instruct",
            maker = "Alibaba Qwen",
            description = "A good balance of speed and quality. Handles Arabic, math and structured output (JSON) well.",
            supports = listOf("Chat", "Arabic", "Math", "JSON"),
            parameters = "1.5B",
            contextTokens = "32K",
            quantization = "Q4_K_M",
            sizeBytes = 1_117_320_736L,
            license = "Apache 2.0",
            url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"
        ),
        OfflineModel(
            id = "qwen2.5-coder-1.5b",
            name = "Qwen2.5 Coder 1.5B Instruct",
            maker = "Alibaba Qwen",
            description = "Trained for code: writes, explains and fixes code in many programming languages.",
            supports = listOf("Code", "92 programming languages", "Chat"),
            parameters = "1.5B",
            contextTokens = "32K",
            quantization = "Q4_K_M",
            sizeBytes = 1_117_320_768L,
            license = "Apache 2.0",
            url = "https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/qwen2.5-coder-1.5b-instruct-q4_k_m.gguf"
        ),
        OfflineModel(
            id = "llama3.2-3b",
            name = "Llama 3.2 3B Instruct",
            maker = "Meta",
            description = "Noticeably smarter than the 1B. Needs a phone with 6 GB of RAM or more.",
            supports = listOf("Chat", "Tool use", "8 languages"),
            parameters = "3.2B",
            contextTokens = "128K",
            quantization = "Q4_K_M",
            sizeBytes = 2_019_377_696L,
            license = "Llama 3.2 Community",
            url = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf"
        ),
        OfflineModel(
            id = "phi3.5-mini",
            name = "Phi-3.5 Mini Instruct",
            maker = "Microsoft",
            description = "The strongest reasoning here, and the largest. Best on phones with 8 GB of RAM.",
            supports = listOf("Reasoning", "Code", "Math", "Long documents"),
            parameters = "3.8B",
            contextTokens = "128K",
            quantization = "Q4_K_M",
            sizeBytes = 2_393_232_672L,
            license = "MIT",
            url = "https://huggingface.co/bartowski/Phi-3.5-mini-instruct-GGUF/resolve/main/Phi-3.5-mini-instruct-Q4_K_M.gguf"
        )
    )
}
