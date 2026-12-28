@file:OptIn(kotlin.time.ExperimentalTime::class)
package kit.app.ui

internal object System { fun currentTimeMillis() = kotlin.time.Clock.System.now().toEpochMilliseconds() }
