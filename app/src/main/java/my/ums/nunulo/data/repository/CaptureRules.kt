package my.ums.nunulo.data.repository

// Rules about where a sighting's location comes from. The examiner's point was that a user could attach any
// location to any photo; these rules (repeated and enforced on the server in before_sighting_insert) mean a
// location is only ever kept when it was read at the moment a camera photo was taken.

/** How the photo got into the app. [value] is the text the database stores. */
enum class PhotoSource(val value: String) {
    /** Taken with the camera just now, so the phone's position is where the plant is. */
    CAMERA("camera"),
    /** Chosen from the gallery: it could have been taken anywhere, at any time. */
    GALLERY("gallery"),
}

/** The location was read from GPS when the camera photo was taken. */
const val LOCATION_GPS_AT_CAPTURE = "gps_at_capture"
/** No usable location: the sighting can be sent and named, but can never appear on the map. */
const val LOCATION_NONE = "none"
/**
 * The photographer said where it was, but no device measured it (a photo sent to the researcher from another
 * phone and logged for them). Set only by an admin; never mapped, because "confirm · wild" needs GPS.
 */
const val LOCATION_REPORTED = "reported"

/**
 * Where a sighting's location comes from. Only a camera photo with a GPS fix counts. A gallery photo never has a
 * location, even if the phone knows where it is right now, because "now" is not when the photo was taken.
 */
fun locationSourceOf(source: PhotoSource, fix: LocationFix?): String =
    if (source == PhotoSource.CAMERA && fix != null) LOCATION_GPS_AT_CAPTURE else LOCATION_NONE
