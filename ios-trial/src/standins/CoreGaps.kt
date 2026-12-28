@file:OptIn(kotlin.time.ExperimentalTime::class)
package kit.core

/** Only "%02d" is used by Kit's core. */
internal fun String.format(vararg args: Any): String {
    var i = 0
    val out = replace("%02d") { args[i++].toString().padStart(2, '0') }
    check('%' !in out) { "Format not supported: $this" }
    return out
}
private fun String.replace(what: String, next: () -> String): String = split(what).let { p -> p.drop(1).fold(p.first()) { a, b -> a + next() + b } }
