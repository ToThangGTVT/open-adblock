package com.utc.color.blockads

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.utc.color.blockads.core.common.ThemeMode
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppBottomSheet
import com.utc.color.blockads.core.designsystem.AppChoice
import com.utc.color.blockads.core.designsystem.AppChoicePreference
import com.utc.color.blockads.core.designsystem.AppChoiceSheet
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPageScope
import com.utc.color.blockads.core.designsystem.AppShell
import com.utc.color.blockads.core.designsystem.AppTab
import com.utc.color.blockads.core.designsystem.AppTheme
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.utc.color.blockads.core.common.R as L10n

/** Sheets and menus must take real touches above the tab bar, which lies outside the page. */
class BottomSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var tab by mutableStateOf(AppTab.Home)

    private fun show(body: @Composable AppPageScope.() -> Unit) = compose.setContent {
        AppTheme(ThemeMode.Light) {
            AppShell(selectedTab = tab, onTab = { tab = it }) { AppPage("Kiểm tra", body = body) }
        }
    }

    @Test
    fun thousandChoicesAreLazyAndTheLastChoiceCanBeSelected() {
        var selected = -1
        val entries = List(1000) { AppChoice("Lựa chọn $it") }
        show {
            var shown by remember { mutableStateOf(true) }
            AppChoiceSheet(shown, "Danh sách dài", entries, 0, onDismiss = { shown = false }) { selected = it }
        }
        text("Lựa chọn 0")
        compose.onNodeWithText("Lựa chọn 999").assertDoesNotExist()
        compose.onNodeWithTag("choice_list").performScrollToIndex(999)
        clickText("Lựa chọn 999")
        await { selected == 999 }
        assertEquals(AppTab.Home, tab)
    }

    @Test
    fun sheetBottomButtonReceivesRealTouchAboveTheTabBar() {
        var pressed = false
        show {
            var shown by remember { mutableStateOf<String?>("Chi tiết") }
            AppBottomSheet(shown, title = { it }, onDismiss = { shown = null }) {
                AppAction("Nút cuối sheet") {
                    pressed = true
                    shown = null
                }
            }
        }
        clickText("Nút cuối sheet")
        await { pressed }
        assertEquals(AppTab.Home, tab)
    }

    /** The log's request sheet crashed on opening: sheets are composed outside the page. */
    @Test
    fun sheetContentCanShowMessages() {
        show {
            var shown by remember { mutableStateOf<String?>("Chi tiết") }
            AppBottomSheet(shown, title = { it }, onDismiss = { shown = null }) {
                val messages = LocalAppMessages.current
                AppAction("Báo kết quả") {
                    messages.show("Đã lưu")
                    shown = null
                }
            }
        }
        clickText("Báo kết quả")
        text("Đã lưu")
    }

    @Test
    fun menuChoiceAndCancelDoNotNavigateToAnUnderlyingTab() {
        var choice by mutableStateOf(0)
        var sheet by mutableStateOf(false)
        show {
            PageList {
                item { AppChoicePreference("Chọn thử", listOf("Một", "Hai", "Ba"), choice) { choice = it } }
            }
            AppChoiceSheet(sheet, "Chọn", listOf(AppChoice("Bốn")), 0, onDismiss = { sheet = false }) {}
        }
        compose.onNodeWithText("Chọn thử").performClick()
        compose.waitForIdle()
        clickMenuItem("Ba")
        await { compose.waitForIdle(); choice == 2 }
        sheet = true
        compose.waitForIdle()
        clickText(appString(L10n.string.cancel))
        await { compose.waitForIdle(); !sheet }
        assertEquals(AppTab.Home, tab)
    }

    @Test
    fun onlyTheChosenTabIsSelected() {
        show {}
        AppTab.entries.forEach { target ->
            compose.onNodeWithTag(target.tag).performClick()
            compose.onNodeWithTag(target.tag).assertIsSelected()
            assertTrue(tab == target)
        }
    }
}
