package com.utc.color.blockads

import android.os.SystemClock
import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

internal val instrumentation get() = InstrumentationRegistry.getInstrumentation()
internal val device get() = UiDevice.getInstance(instrumentation)
internal val targetContext get() = instrumentation.targetContext

/** Compose test tags are exposed as resource ids without a package. */
internal fun res(id: String): BySelector = By.res(id)

internal fun visible(selector: BySelector, timeout: Long = 10_000): UiObject2 =
    checkNotNull(device.wait(Until.findObject(selector), timeout)) { "View did not appear: $selector" }

internal fun text(value: String): UiObject2 = visible(By.text(value))

internal fun clickText(value: String) = text(value).click()

internal fun openTab(id: String) = visible(res(id)).click()

internal fun enterText(value: String) {
    visible(By.clazz(EditText::class.java)).text = value
}

/**
 * Picks [value] in an open menu. A row of the page may show the same text as its current value;
 * that is at the end of the row, while menu entries start at the left.
 */
internal fun clickMenuItem(value: String) {
    SystemClock.sleep(700) // The menu grows into place.
    text(value)
    device.findObjects(By.text(value)).minBy { it.visibleBounds.left }.click()
}

/** Opens the search under the page title and types [value]. */
internal fun search(value: String) {
    visible(By.clazz(EditText::class.java)).click()
    enterText(value)
}

internal fun scrollToText(list: String, value: String) = scrollTo(list, By.text(value))

internal fun scrollTo(list: String, target: BySelector): UiObject2 {
    // Lists run under the title and the floating tab bar, so swipe in the middle and only accept
    // a target that lies between the two.
    val top = device.displayHeight * 3 / 10
    val bottom = device.displayHeight * 8 / 10
    fun reachable() = try {
        visible(res(list)).findObjects(target).firstOrNull { it.visibleCenter.y in top..bottom }
    } catch (_: StaleObjectException) { // The page changed between the two calls; look again.
        null
    }
    val x = device.displayWidth / 2
    for ((from, to) in listOf(bottom to top, top to bottom)) {
        for (attempt in 1..14) {
            reachable()?.let { return it }
            device.swipe(x, from, x, to, 60) // Slow enough not to fling past the target.
            device.waitForIdle()
        }
    }
    error("Could not find $target in $list")
}

internal fun await(timeout: Long = 10_000, condition: () -> Boolean) {
    val deadline = SystemClock.uptimeMillis() + timeout
    do {
        if (condition()) return
        SystemClock.sleep(50)
    } while (SystemClock.uptimeMillis() < deadline)
    check(condition()) { "Condition did not become true within ${timeout}ms" }
}
