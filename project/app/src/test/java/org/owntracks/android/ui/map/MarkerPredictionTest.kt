package org.owntracks.android.ui.map

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerPredictionTest {
  private fun predict(kmh: Int, age: Long, bearing: Int = 0, sos: Boolean = false) =
      MarkerPrediction.predict(50.0, 10.0, 1_000, kmh, bearing, sos, 1_000 + age)

  @Test
  fun `driving north moves the dot north by speed times time`() {
    val (lat, lon) = predict(kmh = 36, age = 10) // 10 m/s for 10 s = 100 m
    assertEquals(50.0 + 100 / 111_195.0, lat, 1e-6)
    assertEquals(10.0, lon, 1e-9)
  }

  @Test
  fun `driving east moves the dot east`() {
    val (lat, lon) = predict(kmh = 36, age = 10, bearing = 90)
    assertEquals(50.0, lat, 1e-6)
    assertEquals(true, lon > 10.0)
  }

  @Test
  fun `never more than MAX_AHEAD_S past the fix`() {
    assertEquals(predict(kmh = 36, age = 45), predict(kmh = 36, age = 120))
  }

  @Test
  fun `the real spot when slow, stale or in SOS`() {
    val real = 50.0 to 10.0
    assertEquals(real, predict(kmh = 5, age = 10))
    assertEquals(real, predict(kmh = 36, age = MarkerPrediction.STALE_S))
    assertEquals(real, predict(kmh = 36, age = 10, sos = true))
  }
}
