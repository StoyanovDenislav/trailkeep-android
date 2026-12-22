package org.owntracks.android.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnSosTest {
  @Test
  fun `our own SOS never counts as a friend's, whatever the device is called`() {
    assertTrue(isOwnLocation("owntracks/test1/kur", "test1", "owntracks/test1/kur"))
    assertTrue(isOwnLocation("owntracks/test1/cheetah", "test1", "owntracks/test1/kur")) // server named the device differently
    assertTrue(isOwnLocation("owntracks/Test1/tablet", "test1", "owntracks/test1/kur")) // another phone on our account
  }

  @Test
  fun `friends are still friends`() {
    assertFalse(isOwnLocation("owntracks/mila/phone", "test1", "owntracks/test1/kur"))
    assertFalse(isOwnLocation("owntracks/test12/phone", "test1", "owntracks/test1/kur"))
    assertFalse(isOwnLocation("NOID", "test1", "owntracks/test1/kur"))
    assertFalse(isOwnLocation("owntracks/mila/phone", "", "owntracks/user/x")) // not set up: nothing is ours by name
  }
}
