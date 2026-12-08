package com.owlex.ai.llm

/** The native side of the engine (src/main/cpp/owlex_llm.cpp). Use [LlmEngine], not this. */
internal object LlamaNative {
    const val RESULT_DONE = 0
    const val RESULT_STOPPED = 1
    const val RESULT_FAILED = -1
    const val RESULT_TOO_LONG = -2

    init {
        System.loadLibrary("owlexllm")
    }

    /** Receives the reply as it is generated; return false to stop. */
    fun interface PieceCallback {
        fun onPiece(bytes: ByteArray): Boolean
    }

    external fun init(nativeLibDir: String)
    external fun load(path: String, contextSize: Int, threads: Int): Long
    external fun free(handle: Long)
    external fun contextSize(handle: Long): Int
    external fun setThreads(handle: Long, threads: Int)
    external fun systemInfo(): String
    external fun benchmark(handle: Long, promptTokens: Int, genTokens: Int): DoubleArray
    external fun generate(
        handle: Long,
        roles: Array<String>,
        contents: Array<String>,
        maxTokens: Int,
        temperature: Float,
        callback: PieceCallback
    ): Int
}
