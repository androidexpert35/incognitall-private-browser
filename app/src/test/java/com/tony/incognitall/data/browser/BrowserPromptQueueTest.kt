package com.tony.incognitall.data.browser

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import org.junit.Test

/** Verifies that every page prompt is completed exactly once, whatever ends it. */
class BrowserPromptQueueTest {

    private var nowMillis = 0L
    private val queue = BrowserPromptQueue { nowMillis }
    private val responses = mutableListOf<Pair<Long, BrowserPromptResponse>>()

    @Test
    fun `given waiting prompt when answered twice then only the first answer is delivered`() {
        val id = enqueueLeavePage()

        queue.respond(id, BrowserPromptResponse.Accepted)
        queue.respond(id, BrowserPromptResponse.Declined)

        assertThat(responses).containsExactly(id to BrowserPromptResponse.Accepted)
        assertThat(queue.activePrompt.value).isNull()
    }

    @Test
    fun `given several prompts when the first is answered then the next becomes active`() {
        val first = enqueueLeavePage()
        val second = enqueueLeavePage()
        assertThat(queue.activePrompt.value?.id).isEqualTo(first)

        queue.respond(first, BrowserPromptResponse.Dismissed)

        assertThat(queue.activePrompt.value?.id).isEqualTo(second)
    }

    @Test
    fun `given waiting prompts when all are dismissed then late answers are ignored`() {
        val first = enqueueLeavePage()
        val second = enqueueLeavePage()

        queue.dismissAll()
        queue.respond(first, BrowserPromptResponse.Accepted)
        queue.dismissAll()

        assertThat(responses).containsExactly(
            first to BrowserPromptResponse.Dismissed,
            second to BrowserPromptResponse.Dismissed,
        ).inOrder()
        assertThat(queue.activePrompt.value).isNull()
    }

    @Test
    fun `given completed prompt when the page updates it then it is not shown again`() {
        val id = enqueueLeavePage()
        queue.respond(id, BrowserPromptResponse.Dismissed)

        queue.update(BrowserPrompt.LeavePage(id))

        assertThat(queue.activePrompt.value).isNull()
    }

    @Test
    fun `given page reopening alerts when each is closed at once then later alerts are dismissed`() {
        repeat(6) {
            val id = enqueueAlert()
            queue.respond(id, BrowserPromptResponse.Accepted)
            nowMillis += 100
        }
        assertThat(responses.map { it.second }.last()).isEqualTo(BrowserPromptResponse.Dismissed)

        nowMillis += 2_000
        val afterPause = enqueueAlert()

        assertThat(queue.activePrompt.value?.id).isEqualTo(afterPause)
    }

    @Test
    fun `given sequential questions when the user takes time to answer then all are shown`() {
        repeat(10) {
            val id = enqueueAlert()
            assertThat(queue.activePrompt.value?.id).isEqualTo(id)
            nowMillis += 1_500
            queue.respond(id, BrowserPromptResponse.Accepted)
        }
    }

    private fun enqueueLeavePage(): Long = enqueue { BrowserPrompt.LeavePage(it) }

    private fun enqueueAlert(): Long = enqueue { BrowserPrompt.Alert(it, "", "message") }

    private fun enqueue(create: (Long) -> BrowserPrompt): Long {
        var id = -1L
        return queue.enqueue(
            create = { assigned -> id = assigned; create(assigned) },
            onResponse = { response -> responses += id to response },
        )
    }
}
