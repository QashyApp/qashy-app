package com.qashyapp.qashy.sync

import android.os.Build
import androidx.annotation.RequiresApi
import javax.net.ssl.SSLParameters

/** Syncing needs this version of Android, the first that can agree on keys the post-quantum way. */
const val SYNC_ANDROID = Build.VERSION_CODES.CINNAMON_BUN

/**
 * The only way two phones may agree on their encryption: X25519 together with ML-KEM, so traffic
 * recorded today stays closed even to a future quantum computer. With nothing else offered, a
 * connection that can't do it fails instead of falling back.
 */
@RequiresApi(SYNC_ANDROID)
fun SSLParameters.postQuantum() {
    namedGroups = arrayOf("X25519MLKEM768")
}
