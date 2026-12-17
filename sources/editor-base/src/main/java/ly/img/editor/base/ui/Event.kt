package ly.img.editor.base.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import ly.img.editor.base.dock.options.format.SizeModeUi
import ly.img.editor.base.dock.options.format.TextOverflowUi
import ly.img.editor.base.dock.options.format.VerticalAlignment
import ly.img.editor.base.dock.options.format.WrapStyle
import ly.img.editor.base.dock.options.format.WritingMode
import ly.img.editor.base.engine.Property
import ly.img.editor.base.engine.PropertyValue
import ly.img.editor.base.timeline.clip.Clip
import ly.img.editor.base.timeline.dragdrop.DropTarget
import ly.img.editor.core.EditorScope
import ly.img.editor.core.UnstableEditorApi
import ly.img.editor.core.configuration.EditorLayout
import ly.img.editor.core.event.EditorEvent
import ly.img.editor.core.library.LibraryCategory
import ly.img.editor.core.library.data.UploadAssetSourceType
import ly.img.editor.core.sheet.SheetState
import ly.img.editor.core.ui.library.state.WrappedAsset
import ly.img.engine.Asset
import ly.img.engine.BlendMode
import ly.img.engine.ContentFillMode
import ly.img.engine.DesignBlock
import ly.img.engine.DesignUnit
import ly.img.engine.FillType
import ly.img.engine.FontUnit
import ly.img.engine.HorizontalAlignment
import ly.img.engine.ListStyle
import ly.img.engine.ScriptStyle
import ly.img.engine.StrokeCornerGeometry
import ly.img.engine.StrokePosition
import ly.img.engine.StrokeStyle
import ly.img.engine.TextCase
import ly.img.engine.Typeface
import kotlin.time.Duration

/**
 * To communicate events from the UI to the ViewModel.
 */
interface Event : EditorEvent {
    data class OnError(
        val throwable: Throwable,
    ) : Event

    data class OnToast(
        @StringRes val text: Int,
    ) : Event

    class OnBackPress(
        val bottomSheetOffset: Float,
        val bottomSheetMaxOffset: Float,
    ) : Event

    object OnCloseInspectorBar : Event

    object OnHideScrimSheet : Event

    data class OnLaunchContractResult(
        val onResult: EditorScope.(Any?) -> Unit,
        val editorScope: EditorScope,
        val result: Any?,
    ) : Event

    data class OnLaunchGetContent(
        val mimeType: String,
        val uploadAssetSourceType: UploadAssetSourceType,
        val designBlock: DesignBlock?, // If not null, then it is a replace event
        val addToBackgroundTrack: Boolean = false,
    ) : Event

    data class OnSystemCameraClick(
        val captureVideo: Boolean,
        val designBlock: DesignBlock?, // If not null, then it is a replace event
        val addToBackgroundTrack: Boolean = false,
    ) : Event

    object OnKeyboardClose : Event

    data class OnKeyboardHeightChange(
        val heightInDp: Float,
    ) : Event

    data class OnCanvasMove(
        val move: Boolean,
    ) : Event

    data class OnLoadScene(
        val inPortraitMode: Boolean,
    ) : Event

    object OnCanvasTouch : Event

    data class EnableHistory(
        val enable: Boolean,
    ) : Event

    object OnResetZoom : Event

    data class OnBottomSheetStateChange(
        val state: SheetState,
    ) : Event

    data class OnBottomSheetHeightChange(
        val sheetHeightDp: Float,
        val sheetMaxHeightDp: Float,
    ) : Event

    data class OnEditorSizeChange(
        val widthDp: Float,
        val heightDp: Float,
    ) : Event

    data class OnNavigationBarSizeChange(
        val widthDp: Float,
        val heightDp: Float,
    ) : Event

    data class OnBottomPanelSizeChange(
        val widthDp: Float,
        val heightDp: Float,
    ) : Event

    data class OnDockSizeChange(
        val widthDp: Float,
        val heightDp: Float,
    ) : Event

    /**
     * The configured layout, which the view model resolves for the editor size and publishes as
     * [ly.img.editor.core.state.EditorState.layout]. [EditorLayout.SIDE_BY_SIDE] says where it resolves to stacked.
     *
     * @param layout the value of [ly.img.editor.core.configuration.EditorConfiguration.layout].
     * @param isRtl whether the layout direction is right to left, which puts the column on the left.
     * @param hasBottomPanel whether [ly.img.editor.core.configuration.EditorConfiguration.bottomPanel] is set and visible.
     */
    data class OnLayoutChange(
        val layout: EditorLayout,
        val isRtl: Boolean,
        val hasBottomPanel: Boolean,
    ) : Event

    data class OnInspectorBarSizeChange(
        val widthDp: Float,
        val heightDp: Float,
    ) : Event

    data class OnPage(
        val page: Int,
    ) : Event

    data object OnPause : Event

    data class OnAddPage(
        val index: Int,
    ) : Event

    data class OnAddPageFromTemplate(
        val index: Int,
    ) : Event

    data class OnInsertPageTemplate(
        val templateUri: Uri,
        val index: Int,
    ) : Event

    data class OnPagesModePageSelectionChange(
        val page: EditorPagesState.Page,
    ) : Event

    data class OnPagesModePageBind(
        val page: EditorPagesState.Page,
        val pageHeight: Int,
    ) : Event

    @UnstableEditorApi
    data class OnTypefaceChange(
        val designBlock: DesignBlock,
        val typeface: Typeface,
    ) : Event

    @UnstableEditorApi
    data class OnFontSizeChange(
        val designBlock: DesignBlock,
        val size: Float,
    ) : Event

    @UnstableEditorApi
    data class OnColorChange(
        val name: String,
        val color: Color,
    ) : Event
}

interface BlockEvent : Event {
    object OnChangeFinish : BlockEvent

    // region Layer Events
    object OnForward : BlockEvent

    data class OnForwardNonSelected(
        val block: DesignBlock,
    ) : BlockEvent

    object OnBackward : BlockEvent

    data class OnBackwardNonSelected(
        val block: DesignBlock,
    ) : BlockEvent

    object OnDuplicate : BlockEvent

    data class OnDuplicateNonSelected(
        val block: DesignBlock,
    ) : BlockEvent

    object OnDelete : BlockEvent

    data class OnDeleteNonSelected(
        val block: DesignBlock,
    ) : BlockEvent

    object ToFront : BlockEvent

    object ToBack : BlockEvent

    data class OnChangeBlendMode(
        val blendMode: BlendMode,
    ) : BlockEvent

    data class OnChangeOpacity(
        val opacity: Float,
    ) : BlockEvent
    // endregion

    // region Fill Events
    object OnDisableFill : BlockEvent

    object OnEnableFill : BlockEvent

    data class OnChangeFillColor(
        val color: Color,
    ) : BlockEvent

    data class OnChangeGradientFillColors(
        val index: Int,
        val color: Color,
    ) : BlockEvent

    data class OnChangeLinearGradientParams(
        val rotationInDegrees: Float,
    ) : BlockEvent

    data class OnChangeRadialGradientParams(
        val centerX: Float,
        val centerY: Float,
        val radius: Float,
    ) : BlockEvent

    data class OnChangeConicalGradientParams(
        val centerX: Float,
        val centerY: Float,
    ) : BlockEvent

    /** Shows handles on the canvas for the gradient fill of the block. */
    object OnEditFillGradientOnCanvas : BlockEvent

    /** Shows handles on the canvas for the gradient that paints the stroke of the block. */
    object OnEditStrokeGradientOnCanvas : BlockEvent

    /** Selects the color stop at [index] of the gradient that the canvas handles edit. */
    data class OnSelectGradientStop(
        val index: Int,
    ) : BlockEvent

    /** Removes the selected color stop of the gradient that the canvas handles edit. */
    object OnRemoveSelectedGradientStop : BlockEvent

    // endregion

    // region Stroke Events
    object OnDisableStroke : BlockEvent

    data class OnChangeStrokeColor(
        val color: Color,
    ) : BlockEvent

    /**
     * Paints the stroke with its color for [FillType.Color], or with a gradient fill of [type] otherwise.
     */
    data class OnChangeStrokeFillStyle(
        val type: FillType,
    ) : BlockEvent

    data class OnChangeStrokeGradientColors(
        val index: Int,
        val color: Color,
    ) : BlockEvent

    data class OnChangeStrokeLinearGradientParams(
        val rotationInDegrees: Float,
    ) : BlockEvent

    data class OnChangeStrokeWidth(
        val width: Float,
    ) : BlockEvent

    data class OnChangeStrokeStyle(
        val style: StrokeStyle,
    ) : BlockEvent

    data class OnChangeFillStyle(
        val type: FillType,
    ) : BlockEvent

    data class OnChangeStrokePosition(
        val position: StrokePosition,
    ) : BlockEvent

    data class OnChangeStrokeCornerGeometry(
        val join: StrokeCornerGeometry,
    ) : BlockEvent
    // endregion

    // region Shape Events
    data class OnChangePolygonSides(
        val sides: Float,
    ) : BlockEvent

    data class OnChangePolygonCornerRadius(
        val sides: Float,
    ) : BlockEvent

    data class OnChangeRectCornerRadius(
        val topLeft: Float,
        val topRight: Float,
        val bottomLeft: Float,
        val bottomRight: Float,
    ) : BlockEvent

    data class OnChangeStarPoints(
        val points: Float,
    ) : BlockEvent

    data class OnChangeStarInnerDiameter(
        val diameter: Float,
    ) : BlockEvent
    // endregion

    // region Text Format Events
    data class OnChangeLetterSpacing(
        val spacing: Float,
    ) : BlockEvent

    /** [scale] is a factor: 1 is the font's own width. */
    data class OnChangeHorizontalScale(
        val scale: Float,
    ) : BlockEvent

    data class OnChangeParagraphSpacing(
        val spacing: Float,
    ) : BlockEvent

    data class OnChangeLineHeight(
        val height: Float,
    ) : BlockEvent

    data class OnChangeSizeMode(
        val sizeMode: SizeModeUi,
    ) : BlockEvent

    data class OnChangeTextOverflow(
        val overflow: TextOverflowUi,
    ) : BlockEvent

    data class OnChangeHyphenation(
        val enabled: Boolean,
    ) : BlockEvent

    /** Turns on fitting the font size to a fixed frame, or turns it off and lets the frame height grow again. */
    data class OnChangeAutomaticFontSize(
        val enabled: Boolean,
    ) : BlockEvent

    data class OnChangeLanguageTag(
        val languageTag: String,
    ) : BlockEvent

    data object OnBoldToggle : BlockEvent

    data object OnItalicToggle : BlockEvent

    data object OnUnderlineToggle : BlockEvent

    data object OnStrikethroughToggle : BlockEvent

    /** Highlights the selected text, or the whole text without a selection, with [color], and turns the highlight on. */
    data class OnChangeTextHighlightColor(
        val color: Color,
    ) : BlockEvent

    /**
     * Turns the highlight of the selected text, or of the whole text without a selection, on or off. Off keeps the color,
     * so on restores it. Text that never had a highlight turns on with the engine's default color.
     */
    data class OnChangeTextHighlightEnabled(
        val enabled: Boolean,
    ) : BlockEvent

    /** Inserts a soft hyphen at the text cursor of the edited text, in place of its selection. */
    data object OnInsertSoftHyphen : BlockEvent

    data class OnChangeHorizontalAlignment(
        val alignment: HorizontalAlignment,
    ) : BlockEvent

    data class OnChangeLetterCasing(
        val casing: TextCase,
    ) : BlockEvent

    data class OnChangeListStyle(
        val listStyle: ListStyle,
    ) : BlockEvent

    data class OnChangeScriptStyle(
        val scriptStyle: ScriptStyle,
    ) : BlockEvent

    data class OnChangeVerticalAlignment(
        val alignment: VerticalAlignment,
    ) : BlockEvent

    data class OnChangeWritingMode(
        val writingMode: WritingMode,
    ) : BlockEvent

    data class OnChangeWrapStyle(
        val wrapStyle: WrapStyle,
    ) : BlockEvent

    data class OnChangeFont(
        val fontUri: Uri,
        val typeface: Typeface,
    ) : BlockEvent

    data class OnChangeFontSize(
        val fontSize: Float,
    ) : BlockEvent

    data class OnChangeTypeface(
        val typeface: Typeface,
    ) : BlockEvent
    // endregion

    // region Text on Path Events
    data class OnSelectTextOnPath(
        /** The curve style-preset asset to apply, or `null` to clear the path. */
        val asset: Asset?,
    ) : BlockEvent

    data class OnChangeTextOnPathFlipped(
        val flipped: Boolean,
    ) : BlockEvent

    data class OnChangeTextOnPathOffset(
        val offset: Float,
    ) : BlockEvent
    // endregion

    // region Adjustments Events
    data class OnReplaceEffect(
        val wrappedAsset: WrappedAsset?,
        val libraryCategory: LibraryCategory,
    ) : BlockEvent
    // endregion

    // region Animations Events
    data class OnReplaceAnimation(
        val designBlock: DesignBlock,
        val sourceId: String,
        val asset: Asset,
    ) : BlockEvent

    data class OnReplaceTransition(
        val sourceId: String,
        val outgoingBlock: DesignBlock,
        val asset: Asset,
    ) : BlockEvent

    data class OnPreviewAnimation(
        val designBlock: DesignBlock,
        val mode: String,
    ) : BlockEvent

    data class OnPreviewTransition(
        val outgoingBlock: DesignBlock,
    ) : BlockEvent

    data class OnApplyTransitionToTrack(
        val outgoingBlock: DesignBlock,
    ) : BlockEvent

    data class OnRemoveTransitionsFromTrack(
        val outgoingBlock: DesignBlock,
    ) : BlockEvent
    // endregion

    // region Captions Events

    /** Styles the selected caption with a preset; the engine syncs the style across the whole caption track. */
    data class OnApplyCaptionPreset(
        val sourceId: String,
        val asset: Asset,
    ) : BlockEvent
    // endregion

    // region Block Property Events
    data class OnChangeProperty(
        val designBlock: DesignBlock,
        val property: Property,
        val newValue: PropertyValue,
    ) : BlockEvent

    /**
     * Sets [property] of the adjustments effect of [designBlock], and appends the effect first when the block has none.
     */
    data class OnChangeAdjustment(
        val designBlock: DesignBlock,
        val property: Property,
        val newValue: PropertyValue,
    ) : BlockEvent
    // endregion

    // region Crop Events
    object OnFlipCropHorizontal : BlockEvent

    data class OnReplaceCropPreset(
        val wrappedAsset: WrappedAsset?,
        val applyOnAllPages: Boolean = false,
    ) : BlockEvent

    data class OnChangeFillMode(
        val contentFillMode: ContentFillMode,
    ) : BlockEvent

    object OnResetCrop : BlockEvent

    data class OnChangePageSize(
        // Null keeps the size of each page on that side, for a side whose pages differ.
        val width: Float?,
        val height: Float?,
        val unit: DesignUnit,
        val unitValue: Float,
        val applyOnAllPages: Boolean = false,
        // When non-null, also updates the scene's font-size unit alongside the design unit.
        val fontUnit: FontUnit? = null,
    ) : BlockEvent

    data class OnCropRotate(
        val scaleRatio: Float,
    ) : BlockEvent

    data class OnCropStraighten(
        val angle: Float,
        val scaleRatio: Float,
    ) : BlockEvent
    // endregion

    // region Speed Events
    data class OnPlaybackSpeedChange(
        val speed: Float,
    ) : BlockEvent

    data class OnPlaybackReversedChange(
        val reversed: Boolean,
    ) : BlockEvent
    // endregion

    // region Volume Events
    data class OnVolumeChange(
        val volume: Float,
    ) : BlockEvent

    object OnToggleMute : BlockEvent
    // endregion

    // region Timeline Events
    object OnDeselect : BlockEvent

    data class OnToggleSelectBlock(
        val block: DesignBlock,
    ) : BlockEvent

    data class OnSelectBlock(
        val block: DesignBlock,
    ) : BlockEvent

    /** [timeOffset] and [duration] are drawn timeline values, as [Clip] holds them: without the transition trims. */
    data class OnUpdateTrim(
        val trimOffset: Duration,
        val timeOffset: Duration,
        val duration: Duration,
    ) : BlockEvent

    /**
     * [duration] is a drawn timeline value, as [Clip] holds it: without the transition trims. [trimOffset], when set, is
     * the new trim offset: the trailing edge of a reversed clip shows the trim start, so its drag moves the trim offset.
     */
    data class OnUpdateDuration(
        val duration: Duration,
        val trimOffset: Duration? = null,
    ) : BlockEvent

    object OnSplit : BlockEvent

    object OnToggleBackgroundTrackAttach : BlockEvent

    data class OnReorder(
        val block: DesignBlock,
        val newIndex: Int,
    ) : BlockEvent

    /**
     * Commit a drag-drop interaction. Dispatched once on release with a valid target.
     *
     * @property clip The dragged clip with its **pre-drag** field values (id, type,
     * timeOffset, duration, etc.).
     * @property target Where the clip should land
     * @property siblingOffsets Final preview offsets resolved by the cascade for any
     * sibling clip that needs to move to make room for the drop. Already includes the
     * dragged clip's snapped position via [target]. Empty when no siblings shift.
     */
    data class OnApplyDrop(
        val clip: Clip,
        val target: DropTarget,
        val siblingOffsets: Map<DesignBlock, Duration>,
    ) : BlockEvent
    // endregion
}
