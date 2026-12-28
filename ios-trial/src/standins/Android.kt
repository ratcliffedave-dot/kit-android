// Just enough of Android's names for the shared screens to compile. The real port replaces each with a small
// "open link / share / pick a date" interface that Android and iPhone both fill in.
package android.content

import android.net.Uri
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication

class Intent(val action: String, val data: Uri? = null) {
    val extras = mutableMapOf<String, String>()
    fun setType(@Suppress("UNUSED_PARAMETER") t: String) = this
    fun putExtra(k: String, v: String): Intent { extras[k] = v; return this }
    fun addFlags(@Suppress("UNUSED_PARAMETER") f: Int) = this

    companion object {
        const val ACTION_SEND = "send"; const val ACTION_VIEW = "view"; const val ACTION_WEB_SEARCH = "web-search"
        const val EXTRA_SUBJECT = "subject"; const val EXTRA_TEXT = "text"; const val FLAG_ACTIVITY_NEW_TASK = 1
        fun createChooser(i: Intent, @Suppress("UNUSED_PARAMETER") title: String) = i
    }
}

class InputStream { fun <T> use(f: (InputStream) -> T): T = f(this); fun readBytes(): ByteArray = error("Not in this trial") }
class ContentResolver { fun openInputStream(@Suppress("UNUSED_PARAMETER") u: Uri): InputStream? = InputStream() }

class Context {
    val contentResolver = ContentResolver()
    fun startActivity(i: Intent) {
        val app = UIApplication.sharedApplication
        when (i.action) {
            Intent.ACTION_VIEW -> app.openURL(NSURL.URLWithString(i.data!!.text)!!, emptyMap<Any?, Any>(), null)
            Intent.ACTION_SEND -> app.keyWindow?.rootViewController?.presentViewController(
                UIActivityViewController(listOf(i.extras[Intent.EXTRA_TEXT].orEmpty()), null), true, null)
            else -> error("No web search app: the caller falls back to a link")
        }
    }
}
