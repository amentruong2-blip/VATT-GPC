
package com.vatt.gpc.ai

object AIBrainRegistry {

    private class PendingBrain(
        override val role: AIBrainRole
    ) : AIBrain {

        override fun process(
            request: AIRequest
        ): AIResult {

            return AIResult(
                role = role,
                success = false,
                output = "${role.displayName} da dang ky, " +
                    "nhung chua ket noi mo hinh AI."
            )
        }
    }

    val brains: List<AIBrain> =
        AIBrainRole.values().map { role ->
            PendingBrain(role)
        }

    val orchestrator = AIOrchestrator(brains)

    fun totalBrains(): Int {
        return brains.size
    }
}
