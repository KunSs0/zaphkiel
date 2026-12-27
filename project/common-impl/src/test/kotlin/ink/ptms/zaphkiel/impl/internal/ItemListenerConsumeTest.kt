package ink.ptms.zaphkiel.impl.internal

import org.junit.Test
import java.util.concurrent.CompletableFuture
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 验证 `ItemListener#dispatchConsume` 的事件派发与回写契约，确保不修改事件物品时放行 Paper 原生扣减。
 */
class ItemListenerConsumeTest {

    @Test
    fun `dispatchConsume does not write back when script is absent or returns null`() {
        var eventFired = false
        var scriptInvoked = false
        val applied = ArrayList<String>()

        ItemListener.dispatchConsume<String>(
            isCancelled = { false },
            fireConsumeEvent = {
                eventFired = true
            },
            invokeConsumeScript = {
                scriptInvoked = true
                null
            },
            applyResult = { value ->
                applied.add(value)
            },
        )

        assertTrue(eventFired)
        assertTrue(scriptInvoked)
        assertTrue(applied.isEmpty())

        ItemListener.dispatchConsume<String>(
            isCancelled = { false },
            fireConsumeEvent = {},
            invokeConsumeScript = {
                CompletableFuture.completedFuture(null)
            },
            applyResult = { value ->
                applied.add(value)
            },
        )

        assertTrue(applied.isEmpty())
    }

    @Test
    fun `dispatchConsume writes back rebuilt result only when completed synchronously and not cancelled`() {
        val applied = ArrayList<String>()

        ItemListener.dispatchConsume<String>(
            isCancelled = { false },
            fireConsumeEvent = {},
            invokeConsumeScript = {
                CompletableFuture.completedFuture("rebuilt_item")
            },
            applyResult = { value ->
                applied.add(value)
            },
        )

        assertEquals(listOf("rebuilt_item"), applied)

        val pending = CompletableFuture<String?>()
        ItemListener.dispatchConsume<String>(
            isCancelled = { false },
            fireConsumeEvent = {},
            invokeConsumeScript = {
                pending
            },
            applyResult = { value ->
                applied.add(value)
            },
        )

        assertEquals(listOf("rebuilt_item"), applied)
    }

    @Test
    fun `dispatchConsume skips script or writeback when event is cancelled`() {
        var cancelled = false
        var scriptInvokedAfterCancel = false
        val applied = ArrayList<String>()

        ItemListener.dispatchConsume<String>(
            isCancelled = { cancelled },
            fireConsumeEvent = {
                cancelled = true
            },
            invokeConsumeScript = {
                scriptInvokedAfterCancel = true
                CompletableFuture.completedFuture("rebuilt_item")
            },
            applyResult = { value ->
                applied.add(value)
            },
        )

        assertFalse(scriptInvokedAfterCancel)
        assertTrue(applied.isEmpty())

        cancelled = false
        ItemListener.dispatchConsume<String>(
            isCancelled = { cancelled },
            fireConsumeEvent = {},
            invokeConsumeScript = {
                cancelled = true
                CompletableFuture.completedFuture("rebuilt_item")
            },
            applyResult = { value ->
                applied.add(value)
            },
        )

        assertTrue(applied.isEmpty())
    }
}
