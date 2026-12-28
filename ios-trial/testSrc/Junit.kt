package org.junit

typealias Test = kotlin.test.Test

/** JUnit's checks (message first), so Kit's Android tests run on iPhone unchanged. */
object Assert {
    fun assertEquals(expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual)
    fun assertEquals(message: String, expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual, message)
    fun assertTrue(ok: Boolean) = kotlin.test.assertTrue(ok)
    fun assertTrue(message: String, ok: Boolean) = kotlin.test.assertTrue(ok, message)
    fun assertFalse(ok: Boolean) = kotlin.test.assertFalse(ok)
    fun assertFalse(message: String, ok: Boolean) = kotlin.test.assertFalse(ok, message)
    fun assertNull(v: Any?) = kotlin.test.assertNull(v)
    fun assertNull(message: String, v: Any?) = kotlin.test.assertNull(v, message)
    fun assertNotNull(v: Any?) { kotlin.test.assertNotNull(v) }
    fun assertNotNull(message: String, v: Any?) { kotlin.test.assertNotNull(v, message) }
}
