package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

class Launcher { fun launch(@Suppress("UNUSED_PARAMETER") types: Array<String>) {} }

/** Choosing a file isn't wired up in this trial. The real port uses the iPhone's Files picker. */
@Composable
fun rememberLauncherForActivityResult(@Suppress("UNUSED_PARAMETER") c: ActivityResultContracts.OpenDocument, @Suppress("UNUSED_PARAMETER") f: (Uri?) -> Unit) = Launcher()
