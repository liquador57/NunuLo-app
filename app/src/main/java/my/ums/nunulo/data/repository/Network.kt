package my.ums.nunulo.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

// Connectivity check used before calls that need the internet straight away (e.g. identify).

/**
 * True when the phone has a working internet connection right now. VALIDATED means Android actually reached
 * the internet, so a Wi-Fi with a login page (no real access) counts as offline.
 */
fun Context.isOnline(): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
