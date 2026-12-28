@file:OptIn(kotlin.time.ExperimentalTime::class)
package kit.app

internal object System { fun currentTimeMillis() = kotlin.time.Clock.System.now().toEpochMilliseconds() }
