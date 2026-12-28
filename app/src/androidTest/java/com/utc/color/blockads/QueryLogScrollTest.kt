package com.utc.color.blockads

import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import com.utc.color.blockads.core.data.QueryLogRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.utc.color.blockads.core.common.R as Strings

class QueryLogScrollTest {
    @get:Rule val activity = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun newestRequestsAppearAtTopAndButtonReturnsFromAnOlderPage() {
        lateinit var queries: QueryLogRepository
        activity.scenario.onActivity {
            queries = ViewModelProvider(it)[MainViewModel::class.java].queries
        }
        val now = System.currentTimeMillis()
        fun domain(index: Int) = "scroll-$now-$index.test"
        fun event(index: Int) = JSONObject()
            .put("domain", domain(index))
            .put("timestamp", now - index)
            .put("blocked", index == -1)
        fun insert(indices: IntRange) {
            queries.onDnsEvents(JSONObject().put("events", JSONArray(indices.map(::event))).put("totals", JSONArray()).toString())
        }
        insert(0..419)
        openTab("log")
        text(domain(0))
        val backToTop = By.desc(appString(Strings.string.back_to_top))
        assertFalse(device.hasObject(backToTop))

        insert(-3..-1)
        text(domain(-3))
        insert(-4..-4)
        val tops = (-4..0).map { text(domain(it)).visibleBounds.top }
        assertTrue(tops.zipWithNext().all { (newer, older) -> newer < older })
        assertFalse(device.hasObject(backToTop))

        // Far enough that the paging source has to load older pages.
        val list = visible(res("query_list")).apply { setGestureMarginPercentage(0.3f) }
        repeat(8) { list.fling(Direction.DOWN, 12_000) }
        device.waitForIdle()
        val rows = By.textStartsWith("scroll-$now-")
        val anchor = device.findObjects(rows).let { it[it.size / 2].text }
        assertTrue("Only reached $anchor", anchor.removePrefix("scroll-$now-").removeSuffix(".test").toInt() > 50)
        insert(-5..-5)
        await { runBlocking { queries.latest(domain(-5)) } != null }
        text(anchor)
        visible(backToTop).click()
        text(domain(-5))
        await { !device.hasObject(backToTop) }

        insert(-17..-6)
        text(domain(-17))
    }

    @Test
    fun tappingARequestOpensItsSheet() {
        lateinit var queries: QueryLogRepository
        activity.scenario.onActivity {
            queries = ViewModelProvider(it)[MainViewModel::class.java].queries
        }
        val domain = "tap-${System.currentTimeMillis()}.test"
        val event = JSONObject().put("domain", domain).put("timestamp", System.currentTimeMillis()).put("blocked", false)
        queries.onDnsEvents(JSONObject().put("events", JSONArray(listOf(event))).put("totals", JSONArray()).toString())
        openTab("log")
        clickText(domain)
        text(appString(Strings.string.allow_action))
        text(appString(Strings.string.block_action))
    }
}
