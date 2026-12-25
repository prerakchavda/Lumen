package com.seerflix.tv.core.tv

import android.os.Build
import org.junit.rules.ExternalResource
import java.lang.reflect.Field

/**
 * Plain JVM tests report SDK 0, for which tvprovider leaves out every column added in Android 8:
 * nearly everything Lumen writes. This runs a test as on a device with [sdk].
 */
class AndroidSdkRule(private val sdk: Int = 34) : ExternalResource() {
    private val field = Build.VERSION::class.java.getField("SDK_INT")

    // The field is final, which plain reflection respects; Unsafe is not on the compile classpath.
    private val unsafeClass = Class.forName("sun.misc.Unsafe")
    private val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    private var original = 0

    override fun before() {
        original = Build.VERSION.SDK_INT
        set(sdk)
    }

    override fun after() = set(original)

    private fun set(value: Int) {
        val base = unsafeClass.getMethod("staticFieldBase", Field::class.java).invoke(unsafe, field)
        val offset = unsafeClass.getMethod("staticFieldOffset", Field::class.java).invoke(unsafe, field)
        unsafeClass.getMethod("putInt", Any::class.java, Long::class.java, Int::class.java)
            .invoke(unsafe, base, offset, value)
    }
}
