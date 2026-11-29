package ly.img.editor.plugin.ai.imageGeneration.component

import android.content.res.Configuration
import androidx.compose.animation.Animatable
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ly.img.editor.core.theme.surface1
import ly.img.editor.core.theme.surface3
import ly.img.editor.core.ui.SheetHeader
import ly.img.editor.plugin.ai.imageGeneration.AIImageGenerationState
import ly.img.editor.plugin.ai.imageGeneration.Format
import ly.img.editor.plugin.ai.imageGeneration.R
import ly.img.editor.plugin.ai.imageGeneration.iconPack.CreateWithAI
import ly.img.editor.plugin.ai.imageGeneration.iconPack.IconPack
import ly.img.editor.plugin.ai.imageGeneration.preview.PreviewTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
internal fun AIImageGenerationContent(
    state: AIImageGenerationState,
    onPromptChange: (String) -> Unit,
    onAddImageClick: () -> Unit,
    onRemoveImageClick: () -> Unit = {},
    onMakeItClick: () -> Boolean,
    onStyleClick: () -> Unit,
    onAspectRatioClick: () -> Unit,
    onCloseSheet: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetHeader(
            title = stringResource(R.string.ly_img_plugin_ai_image_generation_title_ai_image_generation),
            onClose = onCloseSheet,
        )

        val scope = rememberCoroutineScope()
        val borderColor = MaterialTheme.colorScheme.outlineVariant
        val errorColor = MaterialTheme.colorScheme.error
        val animatedBorderColor = remember(borderColor) { Animatable(borderColor) }
        val inputElevation = remember { androidx.compose.animation.core.Animatable(0f) }
        val haptic = LocalHapticFeedback.current

        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .graphicsLayer {
                    shadowElevation = inputElevation.value.dp.toPx()
                    spotShadowColor = errorColor
                    shape = RoundedCornerShape(24.dp)
                    translationY = inputElevation.value * .4f
                }
                .border(
                    width = 1.dp,
                    shape = RoundedCornerShape(24.dp),
                    color = animatedBorderColor.value,
                )
                // The plugin has no dependency on editor-core-ui, so it reads the role behind UiDefaults.controlOnSheetColor.
                .background(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface3,
                ),
        ) {
            if (state.imageUri != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, start = 8.dp),
                ) {
                    AsyncImage(
                        model = state.imageUri,
                        contentDescription = stringResource(R.string.ly_img_plugin_ai_image_generation_button_selected_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onAddImageClick() }
                            .background(
                                color = MaterialTheme.colorScheme.primary,
                            ),
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 8.dp, y = -8.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onRemoveImageClick() }
                            .padding(6.dp)
                            .shadow(
                                elevation = 4.dp,
                                shape = CircleShape,
                            )
                            .background(
                                color = MaterialTheme.colorScheme.surface3,
                                shape = CircleShape,
                            )
                            .padding(2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.ly_img_plugin_ai_image_generation_button_remove_image),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            } else {
                FilledTonalButton(
                    modifier = Modifier
                        .offset(y = (-4).dp)
                        .padding(top = 8.dp, start = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surface1,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    onClick = onAddImageClick,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ly_img_plugin_ai_image_generation_button_add_image_optional),
                    )
                }
            }

            OutlinedTextField(
                value = state.prompt,
                onValueChange = onPromptChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ly_img_plugin_ai_image_generation_placeholder_prompt),
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    errorBorderColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                shape = RoundedCornerShape(8.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Option(
                title = stringResource(R.string.ly_img_plugin_ai_image_generation_button_style),
                text = state.selectedStyle.displayName,
                icon = {
                    StyleIcon(
                        style = state.selectedStyle,
                        modifier = Modifier.size(40.dp),
                    )
                },
                onClick = onStyleClick,
            )

            if (state.imageUri == null) {
                Option(
                    title = stringResource(R.string.ly_img_plugin_ai_image_generation_button_format),
                    text = if (state.selectedFormat == Format.CUSTOM) {
                        "${state.customWidth}×${state.customHeight}"
                    } else {
                        "${state.selectedFormat.ratio} (${state.selectedFormat.label})"
                    },
                    icon = {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .padding(8.dp)
                                .size(20.dp)
                                .border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(4.dp),
                                ),
                        )
                    },
                    onClick = onAspectRatioClick,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = {
                val success = onMakeItClick()
                if (!success) {
                    scope.launch {
                        animatedBorderColor.animateTo(errorColor)
                        animatedBorderColor.animateTo(
                            targetValue = borderColor,
                            animationSpec = spring(stiffness = Spring.StiffnessLow),
                        )
                    }
                    scope.launch {
                        inputElevation.animateTo(10f)
                        inputElevation.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                    scope.launch {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        delay(130)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            },
            modifier = Modifier
                .alpha(
                    if (state.prompt.isBlank()) .4f else 1f,
                )
                .padding(horizontal = 16.dp)
                .fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Icon(
                imageVector = IconPack.CreateWithAI,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.ly_img_plugin_ai_image_generation_button_make_it),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
internal fun AIImageGenerationContentPreview() {
    PreviewTheme {
        Surface {
            AIImageGenerationContent(
                state = AIImageGenerationState(
                    prompt = "",
                ),
                onPromptChange = {},
                onAddImageClick = {},
                onRemoveImageClick = {},
                onMakeItClick = { true },
                onStyleClick = {},
                onAspectRatioClick = {},
                onCloseSheet = {},
            )
        }
    }
}

@Composable
@Preview(name = "With Image - Light")
@Preview(name = "With Image - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
internal fun AIImageGenerationContentWithImagePreview() {
    PreviewTheme {
        Surface {
            AIImageGenerationContent(
                state = AIImageGenerationState(
                    prompt = "A beautiful sunset over mountains",
                    imageUri = "https://picsum.photos/800/600",
                    isImageSelected = true,
                ),
                onPromptChange = {},
                onAddImageClick = {},
                onRemoveImageClick = {},
                onMakeItClick = { true },
                onStyleClick = {},
                onAspectRatioClick = {},
                onCloseSheet = {},
            )
        }
    }
}
