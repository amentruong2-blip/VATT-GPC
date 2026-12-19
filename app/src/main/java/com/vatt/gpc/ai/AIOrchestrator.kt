
package com.vatt.gpc.ai

enum class AIBrainRole(
    val displayName: String,
    val description: String
) {
    DIRECTOR("Director AI", "Dieu phoi quy trinh"),
    SCRIPT("Script AI", "Phan tich kich ban"),
    VISION("Vision AI", "Phan tich hinh anh video"),
    TEMPLATE("Template AI", "Xu ly template"),
    EDITING("Editing AI", "Lap ke hoach dung video"),
    AUDIO("Audio AI", "Xu ly am thanh"),
    QUALITY("Quality AI", "Kiem tra chat luong"),
    EXPORT("Export AI", "Chuan bi xuat video 1080p")
}

data class AIRequest(
    val input: String,
    val context: Map<String, String> = emptyMap()
)

data class AIResult(
    val role: AIBrainRole,
    val success: Boolean,
    val output: String
)

interface AIBrain {
    val role: AIBrainRole

    fun process(request: AIRequest): AIResult
}

class AIOrchestrator(
    private val brains: List<AIBrain> = emptyList()
) {
    fun availableBrains(): List<AIBrainRole> {
        return brains.map { it.role }
    }

    fun run(
        role: AIBrainRole,
        request: AIRequest
    ): AIResult {
        val brain = brains.find { it.role == role }

        return brain?.process(request)
            ?: AIResult(
                role = role,
                success = false,
                output = "AI module chua duoc ket noi."
            )
    }
}
