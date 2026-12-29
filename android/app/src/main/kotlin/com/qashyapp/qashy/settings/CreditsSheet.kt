package com.qashyapp.qashy.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.ui.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val LICENCES = listOf(
    "logos.txt",
    "backdrop.txt",
    "conscrypt.txt",
    "sqlcipher.txt",
    "argon2kt.txt",
    "material-symbols-Apache-2.0.txt",
    "figtree-OFL.txt",
    "bricolage-grotesque-OFL.txt",
)

/** Whose work the app carries, and on what terms. */
@Composable
fun CreditsSheet(onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    val text by produceState("") {
        value = withContext(Dispatchers.IO) {
            LICENCES.joinToString("\n\n") { assets.open("licenses/$it").bufferedReader().use { file -> file.readText() } }
        }
    }
    Sheet(stringResource(R.string.credits), onDismiss) {
        Text(text, color = Qashy.colors.muted, fontSize = 12.sp, lineHeight = 17.sp)
    }
}
