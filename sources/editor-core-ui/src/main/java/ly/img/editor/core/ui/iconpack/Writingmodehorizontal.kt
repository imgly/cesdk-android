package ly.img.editor.core.ui.iconpack

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Butt
import androidx.compose.ui.graphics.StrokeJoin.Companion.Miter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

public val IconPack.Writingmodehorizontal: ImageVector
    get() {
        if (writingmodehorizontal != null) {
            return writingmodehorizontal!!
        }
        writingmodehorizontal = Builder(
            name = "Writingmodehorizontal",
            defaultWidth = 24.0.dp,
            defaultHeight = 24.0.dp,
            viewportWidth = 960.0f,
            viewportHeight = 960.0f,
        ).apply {
            path(
                fill = SolidColor(Color(0xFF000000)),
                stroke = null,
                strokeLineWidth = 0.0f,
                strokeLineCap = Butt,
                strokeLineJoin = Miter,
                strokeLineMiter = 4.0f,
                pathFillType = NonZero,
            ) {
                moveTo(160.0f, 760.0f)
                verticalLineToRelative(-80.0f)
                horizontalLineToRelative(528.0f)
                lineToRelative(-42.0f, -42.0f)
                lineToRelative(56.0f, -56.0f)
                lineToRelative(138.0f, 138.0f)
                lineToRelative(-138.0f, 138.0f)
                lineToRelative(-56.0f, -56.0f)
                lineToRelative(42.0f, -42.0f)
                lineTo(160.0f, 760.0f)
                close()
                moveTo(276.0f, 560.0f)
                lineTo(440.0f, 120.0f)
                horizontalLineToRelative(80.0f)
                lineToRelative(164.0f, 440.0f)
                horizontalLineToRelative(-76.0f)
                lineToRelative(-38.0f, -112.0f)
                lineTo(392.0f, 448.0f)
                lineToRelative(-40.0f, 112.0f)
                horizontalLineToRelative(-76.0f)
                close()
                moveTo(414.0f, 384.0f)
                horizontalLineToRelative(132.0f)
                lineToRelative(-64.0f, -182.0f)
                horizontalLineToRelative(-4.0f)
                lineToRelative(-64.0f, 182.0f)
                close()
            }
        }
            .build()
        return writingmodehorizontal!!
    }

private var writingmodehorizontal: ImageVector? = null

@Preview
@Composable
private fun Preview() = IconPack.Writingmodehorizontal.IconPreview()
