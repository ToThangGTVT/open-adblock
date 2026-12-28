package com.utc.color.blockads.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icons that COUI does not ship. */
internal object AppIcons {
    val Shield by lazy { icon("Shield", 32f, stroke = "M16,3L26,7V14C26,21 22,26 16,29C10,26 6,21 6,14V7Z") }
    val BackToTop by lazy { icon("BackToTop", 24f, stroke = "M5,5H19 M12,19V9 M7,14L12,9L17,14") }

    // Tab icons come in pairs: outline, and filled for the selected tab. COUI only has the pair for
    // Settings, and its Home is always filled, so it looked selected on every tab.
    val Home by lazy { icon("Home", 24f, stroke = "$House M12,15.5V20", width = TabStroke) }
    val HomeFill by lazy { icon("HomeFill", 24f, fill = "$House M11.2,20V15.5H12.8V20Z", stroke = House, width = TabStroke) }
    val Log by lazy { icon("Log", 24f, stroke = Rows, width = TabStroke) }
    val LogFill by lazy { icon("LogFill", 24f, fill = Rows, stroke = Rows, width = TabStroke) }
    val Filters by lazy { icon("Filters", 24f, stroke = Funnel, width = TabStroke) }
    val FiltersFill by lazy { icon("FiltersFill", 24f, fill = Funnel, stroke = Funnel, width = TabStroke) }
    val Firewall by lazy { icon("Firewall", 24f, stroke = "$LockBody $Shackle M12,14V16.5", width = TabStroke) }
    val FirewallFill by lazy {
        icon("FirewallFill", 24f, fill = "$LockBody M11.2,14H12.8V16.8H11.2Z", stroke = "$LockBody $Shackle", width = TabStroke)
    }

    private const val TabStroke = 1.6f
    private const val House = "M4,10.4L12,4L20,10.4V18.5A1.5,1.5 0 0,1 18.5,20H5.5A1.5,1.5 0 0,1 4,18.5Z"
    private const val Rows =
        "M5.5,4.5H18.5A1.5,1.5 0 0,1 20,6V9A1.5,1.5 0 0,1 18.5,10.5H5.5A1.5,1.5 0 0,1 4,9V6A1.5,1.5 0 0,1 5.5,4.5Z " +
            "M5.5,13.5H18.5A1.5,1.5 0 0,1 20,15V18A1.5,1.5 0 0,1 18.5,19.5H5.5A1.5,1.5 0 0,1 4,18V15A1.5,1.5 0 0,1 5.5,13.5Z"
    private const val Funnel = "M4,5H20L14,12.5V19.5L10,17V12.5Z"
    private const val LockBody = "M6.5,10.5H17.5A1.5,1.5 0 0,1 19,12V18.5A1.5,1.5 0 0,1 17.5,20H6.5A1.5,1.5 0 0,1 5,18.5V12A1.5,1.5 0 0,1 6.5,10.5Z"
    private const val Shackle = "M8,10.5V7.5A4,4 0 0,1 16,7.5V10.5"

    private fun icon(name: String, size: Float, stroke: String, fill: String? = null, width: Float = 2f) =
        ImageVector.Builder(name, size.dp, size.dp, size, size).apply {
            if (fill != null) addPath(addPathNodes(fill), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black))
            addPath(
                pathData = addPathNodes(stroke),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
}
