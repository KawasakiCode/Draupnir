package app.financetracker.ui.theme

import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.kyant.shapes.RectangleCornerRadii
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.UnevenRoundedRectangle

/**
 * All shapes use continuous ("squircle") corners, the smooth curve Apple uses instead of a
 * circular arc, so a rounded card never shows the point where the straight edge meets the
 * corner.
 */
object AppShapes {
    /** Cards and grouped list sections. */
    val card = RoundedRectangle(26.dp)

    /** Text fields, small tiles, the selection inside segmented controls. */
    val control = RoundedRectangle(12.dp)

    /** Settings-style icon tiles. */
    val iconTile = RoundedRectangle(8.dp)

    /** Buttons, chips, the tab bar, progress bars. */
    val capsule = Capsule()

    val alert = RoundedRectangle(34.dp)

    val sheet = UnevenRoundedRectangle(RectangleCornerRadii(38.dp, 38.dp, 0.dp, 0.dp))
}
