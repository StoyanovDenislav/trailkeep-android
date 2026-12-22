package org.owntracks.android.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SosStreamTest {
  @Test
  fun `the parser returns each event's data on its blank line and skips keepalives`() {
    val sse = SseLineParser()
    assertNull(sse.feed(": ka"))
    assertNull(sse.feed(""))
    assertNull(sse.feed("event: sos"))
    assertNull(sse.feed("data: [{\"_type\":\"location\"}]"))
    assertEquals("[{\"_type\":\"location\"}]", sse.feed(""))
    assertNull(sse.feed("")) // nothing pending any more
    assertNull(sse.feed("data:a"))
    assertNull(sse.feed("data: b"))
    assertNull(sse.feed("id: 7"))
    assertEquals("a\nb", sse.feed(""))
  }

  @Test
  fun `backoff doubles from 5 seconds up to 5 minutes`() {
    assertEquals(listOf(5L, 10L, 20L, 40L, 80L, 160L, 300L, 300L, 300L), (0..8).map { sosBackoffMs(it) / 1000 })
    assertEquals(300_000L, sosBackoffMs(1000))
  }

  @Test
  fun `the stream is stale when disconnected or silent for over 9 minutes`() {
    val now = 100_000_000L
    assertFalse(isSosStreamStale(true, now - 4 * 60_000L, now)) // one keepalive ago
    assertFalse(isSosStreamStale(true, now - 9 * 60_000L, now))
    assertTrue(isSosStreamStale(true, now - 9 * 60_000L - 1, now))
    assertTrue(isSosStreamStale(false, now, now))
  }
}
