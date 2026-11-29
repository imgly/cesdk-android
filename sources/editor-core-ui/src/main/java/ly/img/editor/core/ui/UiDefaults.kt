package ly.img.editor.core.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ly.img.editor.core.theme.surface1
import ly.img.editor.core.theme.surface3

object UiDefaults {
    val sheetHeaderHeight = 48.dp

    /**
     * The page of every editor sheet.
     *
     * The other surface levels of a sheet depend on what a surface sits on:
     * - [cardColor] for a card or a grouped row on the page.
     * - [controlOnCardColor] for a control on a card, such as a stepper. A tonal level is too close to [cardColor]
     *   to show there, so this is a fill.
     * - [controlOnSheetColor] for a control on the page, such as a search field or a swipe action.
     */
    val sheetColor: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surface

    val cardColor: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surface1

    val controlOnCardColor: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceVariant

    val controlOnSheetColor: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surface3

    val cardColors: CardColors
        @Composable
        get() = CardDefaults.cardColors(containerColor = cardColor)

    val cardColorsExperimental: ly.img.editor.compose.material3.CardColors
        @Composable
        get() = ly.img.editor.compose.material3.CardDefaults.cardColors(containerColor = cardColor)

    val CornerLargeTop = RoundedCornerShape(
        topStart = 16.0.dp,
        topEnd = 16.0.dp,
        bottomEnd = 0.0.dp,
        bottomStart = 0.0.dp,
    )
}

fun Modifier.sheetCardContentModifier(top: Dp = 8.dp) = this
    .padding(top = top, bottom = 0.dp, start = 16.dp, end = 16.dp)
    .navigationBarsPadding()

fun Modifier.sheetScrollableContentModifier() = composed {
    this
        .verticalScroll(rememberScrollState())
        .padding(top = 8.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
        .navigationBarsPadding()
}
