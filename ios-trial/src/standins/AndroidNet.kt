package android.net

class Uri private constructor(val text: String) {
    companion object {
        fun parse(s: String) = Uri(s)
        fun encode(s: String): String = s.encodeToByteArray().joinToString("") { b ->
            val c = b.toInt().toChar()
            if (b >= 0 && (c.isLetterOrDigit() || c in "-_.~")) c.toString() else "%" + (b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')
        }
    }
}
