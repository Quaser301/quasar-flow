package com.example.campbnb

import com.example.campbnb.models.Campsite
import com.example.campbnb.models.LatLng
import com.example.campbnb.models.EMPTY_GEOJSON
import com.example.campbnb.models.MapPin
import com.example.campbnb.models.campsitesToMapPins
import com.example.campbnb.models.circleToGeoJson
import com.example.campbnb.models.distanceKm
import com.example.campbnb.models.featureIdFromJson
import com.example.campbnb.models.findPin
import com.example.campbnb.models.formatDistance
import com.example.campbnb.models.formatLatLng
import com.example.campbnb.models.hasPin
import com.example.campbnb.models.lineToGeoJson
import com.example.campbnb.models.parseLatLng
import com.example.campbnb.models.pinsBeyondRadius
import com.example.campbnb.models.pinsToGeoJson
import com.example.campbnb.models.pinsWithinRadius
import com.example.campbnb.models.pointToGeoJson
import com.example.campbnb.models.zoomForRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOTICE: The cases below the first pass were added by Qwen 3.8 Flash IQ1_M against the
 * pinned contract in documentation/spec/models.md; the verbatim prompts are recorded in
 * AI_Disclosure/Wyatt_AI_Use.md.
 *
 * Covers the pure map helpers behind the campsite map view (WOW factor).
 */
class GeoUtilsTest {

    private val edmonton = LatLng(53.5461, -113.4938)
    private val calgary = LatLng(51.0447, -114.0719)

    @Test
    fun test_parse_reads_latitude_and_longitude() {
        assertEquals(LatLng(53.41, -117.58), parseLatLng("53.41, -117.58"))
        assertEquals(LatLng(53.41, -117.58), parseLatLng("53.41,-117.58"))
    }

    @Test
    fun test_parse_rejects_text_and_out_of_range_values() {
        assertNull(parseLatLng("Banff"))
        assertNull(parseLatLng("91.0, 10.0"))
        assertNull(parseLatLng("10.0, 181.0"))
        assertNull(parseLatLng("NaN, 5"))
        assertNull(parseLatLng("1, 2, 3"))
        assertNull(parseLatLng(""))
    }

    @Test
    fun test_format_uses_a_dot_decimal_and_parses_back() {
        val text = formatLatLng(LatLng(53.41, -117.58))
        assertEquals("53.41000, -117.58000", text)
        assertEquals(LatLng(53.41, -117.58), parseLatLng(text))
    }

    @Test
    fun test_distance_edmonton_to_calgary_is_about_281_km() {
        assertEquals(281.0, distanceKm(edmonton, calgary), 5.0)
    }

    @Test
    fun test_radius_keeps_only_pins_inside_it() {
        val near = MapPin("near", "Near", 53.55, -113.50)
        val far = MapPin("far", "Far", calgary.latitude, calgary.longitude)
        val pins = listOf(near, far)

        assertEquals(listOf(near), pinsWithinRadius(pins, edmonton, 50.0))
        assertEquals(pins, pinsWithinRadius(pins, edmonton, 300.0))
    }

    @Test
    fun test_only_campsites_with_a_readable_location_get_a_pin() {
        val good = Campsite(campName = "Good", geoLocation = "53.4, -117.5").also { it.id = "good" }
        val junk = Campsite(campName = "Junk", geoLocation = "Banff").also { it.id = "junk" }

        val pins = campsitesToMapPins(listOf(good, junk))

        assertEquals(1, pins.size)
        assertEquals("good", pins[0].id)
    }

    @Test
    fun test_feature_id_is_read_from_feature_json() {
        val json = "{\"type\":\"Feature\",\"properties\":{\"id\":\"abc\"},\"geometry\":null}"
        assertEquals("abc", featureIdFromJson(json))
        assertNull(featureIdFromJson("not json"))
    }

    @Test
    fun test_a_bigger_radius_zooms_further_out() {
        assertTrue(zoomForRadius(53.5, 100.0) < zoomForRadius(53.5, 10.0))
    }

    @Test
    fun test_distance_text_switches_units() {
        assertEquals("850 m", formatDistance(0.85))
        assertEquals("4.3 km", formatDistance(4.26))
        assertEquals("128 km", formatDistance(127.6))
    }

    /** The bound itself is inside (models.md: keeps pins at `distance <= radiusKm`), so a
     * pin sitting on the centre survives even a zero radius. */
    @Test
    fun test_radius_keeps_a_pin_sitting_on_the_bound_itself() {
        val at = MapPin("at", "At", edmonton.latitude, edmonton.longitude)
        assertEquals(listOf(at), pinsWithinRadius(listOf(at), edmonton, 0.0))
    }

    /** A tap finds the record back through the pin's own id; a null id finds nothing, and
     * an id no pin carries is not a pin. */
    @Test
    fun test_a_pin_is_found_back_by_its_own_id() {
        val pins = listOf(
            MapPin("one", "One", 53.5, -113.5),
            MapPin("two", "Two", 51.0, -114.0)
        )

        assertEquals(pins[0], findPin(pins, "one"))
        assertNull(findPin(pins, null))
        assertNull(findPin(pins, "three"))
        assertTrue(hasPin(pins, "two"))
        assertFalse(hasPin(pins, "three"))
    }

    /** The map library rejects anything outside 3.0..16.0, so the helper never answers
     * anything outside it (models.md). */
    @Test
    fun test_zoom_never_leaves_the_range_the_map_accepts() {
        assertTrue(zoomForRadius(53.5, 100000.0) == 3.0)
        assertTrue(zoomForRadius(53.5, 0.001) == 16.0)
    }

    /** A null point or a null endpoint answers the empty collection — never a feature with
     * nothing in it (models.md). */
    @Test
    fun test_a_missing_point_writes_an_empty_collection() {
        assertEquals(EMPTY_GEOJSON, pointToGeoJson(null))
        assertEquals(EMPTY_GEOJSON, lineToGeoJson(null, edmonton))
        assertEquals(EMPTY_GEOJSON, lineToGeoJson(edmonton, null))
    }

    /** The ring closes exactly: its first position and its last position are the same one. */
    @Test
    fun test_the_ring_closes_on_itself() {
        val ring = circleToGeoJson(edmonton, 100.0)
        val pairs = ring.split("[").filter { it.contains(",") && !it.contains("\"") }.map { it.substringBefore("]") }
        assertEquals(pairs[0], pairs[pairs.size - 1])
    }

    /** The id property is what is read back; valid JSON that carries none answers null. */
    @Test
    fun test_feature_id_is_absent_for_json_that_has_none() {
        assertNull(featureIdFromJson("{\"type\":\"Feature\",\"properties\":{},\"geometry\":null}"))
    }

    /** GeoJSON coordinates are always [longitude, latitude] (models.md). */
    @Test
    fun test_coordinates_are_written_longitude_first() {
        val json = pinsToGeoJson(listOf(MapPin("z", "Z", 8.0, 9.0)))
        assertTrue(json.indexOf("9") < json.indexOf("8"))
    }

    @Test
    fun test_beyond_radius_is_the_complement_of_within_radius() {
        val near = MapPin("near", "Near", 53.55, -113.50)
        val far = MapPin("far", "Far", calgary.latitude, calgary.longitude)
        val pins = listOf(near, far)

        assertEquals(listOf(far), pinsBeyondRadius(pins, edmonton, 50.0))
        assertEquals(emptyList<MapPin>(), pinsBeyondRadius(pins, edmonton, 300.0))
    }
}