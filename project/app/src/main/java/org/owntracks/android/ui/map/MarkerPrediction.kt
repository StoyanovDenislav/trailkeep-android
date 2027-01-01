package org.owntracks.android.ui.map

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.owntracks.android.location.LatLng

/**
 * Smooth markers: between fixes, a moving friend's dot carries on along their heading at their last
 * speed, briefly, so it glides instead of jumping. Honest by design: only while clearly moving, at
 * most [MAX_AHEAD_S] past the last real fix, the real spot once the fix is [STALE_S] old, never in
 * an SOS. The web map (frontend/src/predict.js) uses the same rules.
 */
object MarkerPrediction {
  const val MIN_KMH = 8 // below this, GPS headings are too noisy to follow
  const val MAX_AHEAD_S = 45L
  const val STALE_S = 180L
  private const val EARTH_M = 6_371_000.0

  fun predict(
      lat: Double,
      lon: Double,
      fixAtS: Long,
      kmh: Int,
      bearingDeg: Int,
      sos: Boolean,
      nowS: Long,
  ): Pair<Double, Double> {
    val age = nowS - fixAtS
    if (sos || kmh < MIN_KMH || age <= 0 || age >= STALE_S) return lat to lon
    val metres = kmh / 3.6 * minOf(age, MAX_AHEAD_S)
    val b = bearingDeg * PI / 180
    val dLat = metres * cos(b) / EARTH_M * 180 / PI
    val dLon = metres * sin(b) / (EARTH_M * cos(lat * PI / 180)) * 180 / PI
    return (lat + dLat) to (lon + dLon)
  }

  /** One animation step from where the dot is drawn towards where it should be. */
  fun glide(from: LatLng, to: Pair<Double, Double>, step: Double = 0.35): LatLng {
    val lat = from.latitude.value
    val lon = from.longitude.value
    return LatLng(lat + (to.first - lat) * step, lon + (to.second - lon) * step)
  }
}
