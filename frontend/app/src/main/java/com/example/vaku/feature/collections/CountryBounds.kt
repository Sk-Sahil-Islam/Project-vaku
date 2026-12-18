package com.example.vaku.feature.collections

/**
 * Where a country is on the map, as west, south, east, north in degrees (rounded to about half a degree).
 * The Map opens on the country the person is in, and this is how it knows how far to zoom. It is a table on
 * purpose: it works offline and needs no lookup. Only the main body of a country is boxed (Alaska, Hawaii,
 * overseas territories and far islands are left out), so a big country fills the screen instead of the whole world.
 *
 * A country that is not in the list simply opens on the whole world.
 */
internal object CountryBounds {

    /** [west, south, east, north] for a two-letter country code (any case), or null when it is not in the table. */
    fun of(code: String?): DoubleArray? = code?.uppercase()?.let { table[it] }

    /** The whole populated world, for when the country is unknown. */
    val World = doubleArrayOf(-170.0, -56.0, 180.0, 72.0)

    private fun b(w: Double, s: Double, e: Double, n: Double) = doubleArrayOf(w, s, e, n)

    private val table: Map<String, DoubleArray> = mapOf(
        // South Asia
        "IN" to b(68.1, 6.7, 97.4, 35.7), "PK" to b(60.9, 23.7, 77.8, 37.1), "BD" to b(88.0, 20.7, 92.7, 26.6),
        "LK" to b(79.6, 5.9, 81.9, 9.9), "NP" to b(80.0, 26.3, 88.2, 30.4), "BT" to b(88.7, 26.7, 92.1, 28.3),
        "MV" to b(72.6, -0.7, 73.8, 7.1), "AF" to b(60.5, 29.4, 74.9, 38.5),
        // East and South-East Asia
        "CN" to b(73.5, 18.2, 134.8, 53.6), "JP" to b(129.4, 31.0, 145.6, 45.6), "KR" to b(125.0, 33.1, 129.6, 38.6),
        "KP" to b(124.2, 37.7, 130.7, 43.0), "TW" to b(120.0, 21.9, 122.0, 25.3), "HK" to b(113.8, 22.15, 114.4, 22.6),
        "MN" to b(87.7, 41.6, 119.9, 52.2), "SG" to b(103.6, 1.2, 104.1, 1.5), "MY" to b(99.6, 0.8, 119.3, 7.4),
        "TH" to b(97.3, 5.6, 105.7, 20.5), "VN" to b(102.1, 8.5, 109.5, 23.4), "KH" to b(102.3, 10.4, 107.6, 14.7),
        "LA" to b(100.1, 13.9, 107.7, 22.5), "MM" to b(92.2, 9.6, 101.2, 28.5), "ID" to b(95.0, -11.0, 141.0, 6.0),
        "PH" to b(116.9, 4.6, 126.6, 21.1),
        // Middle East and Central Asia
        "IR" to b(44.0, 25.1, 63.3, 39.8), "IQ" to b(38.8, 29.1, 48.6, 37.4), "IL" to b(34.2, 29.5, 35.9, 33.3),
        "JO" to b(34.9, 29.2, 39.3, 33.4), "LB" to b(35.1, 33.0, 36.6, 34.7), "SA" to b(34.5, 16.4, 55.7, 32.2),
        "AE" to b(51.5, 22.6, 56.4, 26.1), "QA" to b(50.7, 24.5, 51.7, 26.2), "KW" to b(46.5, 28.5, 48.5, 30.1),
        "BH" to b(50.4, 25.8, 50.8, 26.3), "OM" to b(52.0, 16.6, 59.9, 26.4), "TR" to b(26.0, 35.8, 44.8, 42.1),
        "KZ" to b(46.5, 40.6, 87.3, 55.4), "UZ" to b(56.0, 37.2, 73.1, 45.6), "GE" to b(40.0, 41.0, 46.7, 43.6),
        "AM" to b(43.4, 38.8, 46.6, 41.3), "AZ" to b(44.8, 38.4, 50.4, 41.9), "CY" to b(32.2, 34.6, 34.6, 35.7),
        // Europe
        "GB" to b(-8.2, 49.9, 1.8, 60.9), "IE" to b(-10.7, 51.4, -5.9, 55.4), "FR" to b(-5.2, 42.3, 8.3, 51.1),
        "DE" to b(5.9, 47.3, 15.0, 55.1), "ES" to b(-9.4, 35.9, 4.4, 43.8), "PT" to b(-9.6, 36.9, -6.2, 42.2),
        "IT" to b(6.6, 36.6, 18.5, 47.1), "NL" to b(3.3, 50.7, 7.2, 53.6), "BE" to b(2.5, 49.5, 6.4, 51.5),
        "LU" to b(5.7, 49.4, 6.5, 50.2), "CH" to b(5.9, 45.8, 10.5, 47.8), "AT" to b(9.5, 46.4, 17.2, 49.0),
        "SE" to b(11.1, 55.3, 24.2, 69.1), "NO" to b(4.6, 58.0, 31.1, 71.2), "FI" to b(20.5, 59.8, 31.6, 70.1),
        "DK" to b(8.0, 54.5, 15.2, 57.8), "IS" to b(-24.5, 63.3, -13.5, 66.6), "PL" to b(14.1, 49.0, 24.2, 54.9),
        "CZ" to b(12.1, 48.6, 18.9, 51.1), "SK" to b(16.8, 47.7, 22.6, 49.6), "HU" to b(16.1, 45.7, 22.9, 48.6),
        "RO" to b(20.3, 43.6, 29.7, 48.3), "BG" to b(22.4, 41.2, 28.6, 44.2), "GR" to b(19.4, 34.8, 28.2, 41.7),
        "RS" to b(18.8, 42.2, 23.0, 46.2), "HR" to b(13.5, 42.4, 19.4, 46.6), "SI" to b(13.4, 45.4, 16.6, 46.9),
        "BA" to b(15.7, 42.6, 19.6, 45.3), "AL" to b(19.3, 39.6, 21.1, 42.7), "MT" to b(14.2, 35.8, 14.6, 36.1),
        "EE" to b(21.8, 57.5, 28.2, 59.7), "LV" to b(21.0, 55.7, 28.2, 58.1), "LT" to b(21.0, 53.9, 26.8, 56.5),
        "UA" to b(22.1, 44.4, 40.2, 52.4), "RU" to b(28.0, 42.0, 150.0, 68.0),
        // Africa
        "EG" to b(24.7, 22.0, 36.9, 31.7), "MA" to b(-13.2, 27.7, -1.0, 35.9), "DZ" to b(-8.7, 19.0, 12.0, 37.1),
        "TN" to b(7.5, 30.2, 11.6, 37.5), "NG" to b(2.7, 4.3, 14.7, 13.9), "GH" to b(-3.3, 4.7, 1.2, 11.2),
        "SN" to b(-17.6, 12.3, -11.4, 16.7), "CI" to b(-8.6, 4.4, -2.5, 10.7), "CM" to b(8.5, 1.7, 16.2, 13.1),
        "KE" to b(33.9, -4.7, 41.9, 5.0), "TZ" to b(29.3, -11.7, 40.4, -1.0), "UG" to b(29.6, -1.5, 35.0, 4.2),
        "ET" to b(33.0, 3.4, 48.0, 14.9), "AO" to b(11.7, -18.0, 24.1, -4.4), "ZA" to b(16.5, -34.9, 32.9, -22.1),
        "ZW" to b(25.2, -22.4, 33.1, -15.6), "BW" to b(20.0, -26.9, 29.4, -17.8), "NA" to b(11.7, -29.0, 25.3, -16.9),
        "MZ" to b(30.2, -26.9, 40.9, -10.5), "MG" to b(43.2, -25.6, 50.5, -12.0), "MU" to b(57.3, -20.5, 57.8, -19.9),
        // Oceania
        "AU" to b(113.0, -39.2, 153.7, -10.7), "NZ" to b(166.4, -47.3, 178.6, -34.4), "FJ" to b(177.0, -19.2, 179.9, -16.0),
        // North and Central America, Caribbean
        "US" to b(-125.0, 24.4, -66.9, 49.4), "CA" to b(-141.0, 42.0, -52.0, 65.0), "MX" to b(-118.4, 14.5, -86.7, 32.7),
        "GT" to b(-92.3, 13.7, -88.2, 17.8), "CR" to b(-86.0, 8.0, -82.5, 11.2), "PA" to b(-83.0, 7.2, -77.2, 9.7),
        "CU" to b(-85.0, 19.8, -74.1, 23.3), "DO" to b(-72.0, 17.5, -68.3, 19.9), "JM" to b(-78.4, 17.7, -76.2, 18.5),
        "PR" to b(-67.3, 17.9, -65.2, 18.5), "BS" to b(-79.3, 20.9, -72.7, 27.3),
        // South America
        "BR" to b(-74.0, -33.8, -34.8, 5.3), "AR" to b(-73.6, -55.1, -53.6, -21.8), "CL" to b(-75.6, -55.9, -66.4, -17.5),
        "CO" to b(-79.0, -4.2, -66.9, 12.5), "VE" to b(-73.4, 0.6, -59.8, 12.2), "EC" to b(-81.1, -5.0, -75.2, 1.4),
        "PE" to b(-81.3, -18.4, -68.7, -0.1), "BO" to b(-69.6, -22.9, -57.5, -9.7), "UY" to b(-58.4, -35.0, -53.1, -30.1),
        "PY" to b(-62.6, -27.6, -54.3, -19.3),
    )
}