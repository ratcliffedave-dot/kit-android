@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package android.app

import android.content.Context
import kotlinx.cinterop.BetaInteropApi
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDateComponents
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleActionSheet
import platform.UIKit.UIApplication
import platform.UIKit.UIDatePicker
import platform.UIKit.UIDatePickerMode
import platform.UIKit.UIDatePickerStyle

object SearchManager { const val QUERY = "query" }

/** Android's date and time boxes, shown as the iPhone's own wheels. */
private fun wheels(mode: UIDatePickerMode, from: NSDateComponents, done: (NSDateComponents) -> Unit) {
    val cal = NSCalendar.currentCalendar
    val picker = UIDatePicker(CGRectMake(0.0, 10.0, 360.0, 200.0))
    picker.datePickerMode = mode
    picker.preferredDatePickerStyle = UIDatePickerStyle.UIDatePickerStyleWheels
    cal.dateFromComponents(from)?.let { picker.date = it }
    val box = UIAlertController.alertControllerWithTitle("\n\n\n\n\n\n\n\n\n\n", null, UIAlertControllerStyleActionSheet)
    box.view.addSubview(picker)
    box.addAction(UIAlertAction.actionWithTitle("Set", UIAlertActionStyleDefault) {
        done(cal.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or NSCalendarUnitHour or NSCalendarUnitMinute, picker.date))
    })
    box.addAction(UIAlertAction.actionWithTitle("Cancel", UIAlertActionStyleCancel, null))
    UIApplication.sharedApplication.keyWindow?.rootViewController?.presentViewController(box, true, null)
}

class DatePickerDialog(@Suppress("UNUSED_PARAMETER") c: Context, val set: (Any?, Int, Int, Int) -> Unit, val y: Int, val m: Int, val d: Int) {
    fun show() = wheels(UIDatePickerMode.UIDatePickerModeDate, NSDateComponents().also { it.year = y.toLong(); it.month = m + 1L; it.day = d.toLong() }) {
        set(null, it.year.toInt(), it.month.toInt() - 1, it.day.toInt())
    }
}

class TimePickerDialog(@Suppress("UNUSED_PARAMETER") c: Context, val set: (Any?, Int, Int) -> Unit, val h: Int, val m: Int, @Suppress("UNUSED_PARAMETER") h24: Boolean) {
    fun show() = wheels(UIDatePickerMode.UIDatePickerModeTime, NSDateComponents().also { it.year = 2026; it.month = 1; it.day = 1; it.hour = h.toLong(); it.minute = m.toLong() }) {
        set(null, it.hour.toInt(), it.minute.toInt())
    }
}
