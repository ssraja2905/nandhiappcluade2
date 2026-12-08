package com.example

import com.example.data.repository.NandhiRepository
import com.example.util.LocationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyServiceMapTest {

  @Test
  fun `distance formatting displays meters under 1 km and rounded km above 1 km`() {
    assertEquals("450 m away", LocationUtils.formatDistance(0.45))
    assertEquals("50 m away", LocationUtils.formatDistance(0.01))
    assertEquals("2.4 km away", LocationUtils.formatDistance(2.36))

    assertEquals("750 m", LocationUtils.formatShortDistance(0.75))
    assertEquals("3.2 km", LocationUtils.formatShortDistance(3.18))
  }

  @Test
  fun `updateUserCoordinates updates GPS state and sorts service centers by distance`() {
    // Choose Chennai coordinates (13.0827, 80.2707)
    NandhiRepository.updateUserCoordinates(13.0827, 80.2707)

    assertTrue(NandhiRepository.isUsingGpsLocation.value)
    assertEquals(13.0827, NandiLat(), 0.0001)
    assertEquals(80.2707, NandhiRepository.userLongitude.value ?: 0.0, 0.0001)
    assertTrue(NandhiRepository.currentLocation.value.contains("Chennai", ignoreCase = true))

    val distances = NandhiRepository.workshops.value.map { it.distanceKm }
    assertTrue(distances.isNotEmpty())
    assertEquals(distances.sorted(), distances)

    // Manual location selection clears live GPS flag and recalculates distances
    NandhiRepository.setLocation("Coimbatore, Tamil Nadu")
    assertFalse(NandhiRepository.isUsingGpsLocation.value)
    assertEquals("Coimbatore, Tamil Nadu", NandhiRepository.currentLocation.value)
  }

  private fun NandiLat(): Double = NandhiRepository.userLatitude.value ?: 0.0
}
