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

public val IconPack.Writingmodeverticallr: ImageVector
    get() {
        if (writingmodeverticallr != null) {
            return writingmodeverticallr!!
        }
        writingmodeverticallr = Builder(
            name = "Writingmodeverticallr",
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
                moveToRelative(508.0f, 640.0f)
                lineToRelative(-164.0f, -440.0f)
                horizontalLineToRelative(-80.0f)
                lineToRelative(-164.0f, 440.0f)
                horizontalLineToRelative(76.0f)
                lineToRelative(40.0f, -112.0f)
                lineTo(392.0f, 528.0f)
                lineToRelative(40.0f, 112.0f)
                horizontalLineToRelative(76.0f)
                close()
                moveTo(370.0f, 464.0f)
                horizontalLineToRelative(-132.0f)
                lineToRelative(64.0f, -182.0f)
                horizontalLineToRelative(4.0f)
                lineToRelative(64.0f, 182.0f)
                close()
                moveTo(704.0f, 800.0f)
                lineTo(844.0f, 660.0f)
                lineToRelative(-56.0f, -56.0f)
                lineToRelative(-44.0f, 42.0f)
                verticalLineToRelative(-526.0f)
                horizontalLineToRelative(-80.0f)
                verticalLineToRelative(526.0f)
                lineToRelative(-44.0f, -42.0f)
                lineToRelative(-56.0f, 56.0f)
                lineToRelative(140.0f, 140.0f)
                close()
            }
        }
            .build()
        return writingmodeverticallr!!
    }

private var writingmodeverticallr: ImageVector? = null

@Preview
@Composable
private fun Preview() = IconPack.Writingmodeverticallr.IconPreview()
