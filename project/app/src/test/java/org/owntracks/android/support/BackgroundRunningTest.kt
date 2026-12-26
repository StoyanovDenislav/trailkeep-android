package org.owntracks.android.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.owntracks.android.support.BackgroundRunning.OemLimits

class BackgroundRunningTest {
  @Test
  fun `phone makers with their own app killers get steps, plain Android doesn't`() {
    assertEquals(OemLimits.XIAOMI, BackgroundRunning.oemLimits("Xiaomi"))
    assertEquals(OemLimits.XIAOMI, BackgroundRunning.oemLimits("POCO"))
    assertEquals(OemLimits.SAMSUNG, BackgroundRunning.oemLimits("samsung"))
    assertEquals(OemLimits.OTHER, BackgroundRunning.oemLimits("OnePlus"))
    assertNull(BackgroundRunning.oemLimits("Google")) // Pixel and GrapheneOS
    assertNull(BackgroundRunning.oemLimits("Fairphone"))
  }
}
