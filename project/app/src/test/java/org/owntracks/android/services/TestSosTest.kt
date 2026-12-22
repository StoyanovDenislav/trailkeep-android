package org.owntracks.android.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.owntracks.android.model.Contact
import org.owntracks.android.model.Parser
import org.owntracks.android.model.messages.MessageLocation

class TestSosTest {
  private fun contactFrom(json: String) =
      Contact("owntracks/mila/phone").apply {
        setLocationFromMessageLocation(Parser(null).fromJson(json) as MessageLocation)
      }

  @Test
  fun `a test marker is announced once and never shows as an SOS`() {
    val contact =
        contactFrom("""{"_type":"location","lat":51.0,"lon":0.3,"tst":1700000000,"tid":"mi","sosTest":1766400000}""")
    assertFalse(contact.sos)
    assertNull(contact.sosReason)
    assertEquals(1766400000L, testSosToAnnounce(contact, null))
    assertNull(testSosToAnnounce(contact, 1766400000L)) // same test again: quiet
    assertEquals(1766400000L, testSosToAnnounce(contact, 1766300000L)) // a newer test
  }

  @Test
  fun `a real SOS is not a test`() {
    val contact =
        contactFrom("""{"_type":"location","lat":51.0,"lon":0.3,"tst":1700000000,"tid":"mi","sos":true,"sosReason":"crash"}""")
    assertTrue(contact.sos)
    assertNull(testSosToAnnounce(contact, null))
  }

  @Test
  fun `the marker goes away with the next location without it`() {
    val contact =
        contactFrom("""{"_type":"location","lat":51.0,"lon":0.3,"tst":1700000000,"tid":"mi","sosTest":5}""")
    contact.setLocationFromMessageLocation(
        Parser(null).fromJson("""{"_type":"location","lat":51.0,"lon":0.3,"tst":1700000010,"tid":"mi"}""")
            as MessageLocation)
    assertNull(testSosToAnnounce(contact, null))
  }
}
