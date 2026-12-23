package com.fearmikey.garage.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A11: delete with Undo never re-inserts; each item is deleted for real exactly once, or not at all. */
class PendingDeleteTest {

    private data class Entry(val id: Long)

    @Test
    fun `undo keeps the item and nothing is deleted`() {
        val pending = PendingDelete<Entry>()
        val oil = Entry(1)
        assertNull(pending.request(oil))
        assertSame(oil, pending.item)
        assertTrue(pending.undo(oil))
        assertNull(pending.item)
        assertNull(pending.settleAll())
    }

    @Test
    fun `timeout hands the item over for the real delete once`() {
        val pending = PendingDelete<Entry>()
        val oil = Entry(1)
        pending.request(oil)
        assertSame(oil, pending.settle(oil))
        assertNull(pending.settle(oil))
        assertFalse(pending.undo(oil))
    }

    @Test
    fun `a second delete deletes the first one right away`() {
        val pending = PendingDelete<Entry>()
        val oil = Entry(1)
        val wipers = Entry(2)
        pending.request(oil)
        assertSame(oil, pending.request(wipers))
        // The first snackbar's late timeout or Undo no longer touches anything.
        assertNull(pending.settle(oil))
        assertFalse(pending.undo(oil))
        assertSame(wipers, pending.item)
    }

    @Test
    fun `leaving the screen deletes what is pending`() {
        val pending = PendingDelete<Entry>()
        pending.request(Entry(3))
        assertEquals(Entry(3), pending.settleAll())
        assertNull(pending.item)
    }
}
