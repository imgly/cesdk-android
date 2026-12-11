package ly.img.editor.base.ui.handler

import android.util.Log
import ly.img.editor.base.dock.options.crop.getNormalizedDegrees
import ly.img.editor.base.dock.options.crop.getRotationDegrees
import ly.img.editor.base.ui.BlockEvent
import ly.img.editor.base.withTemporaryPageResizeInteraction
import ly.img.editor.core.ui.EventsHandler
import ly.img.editor.core.ui.engine.getScene
import ly.img.editor.core.ui.inject
import ly.img.editor.core.ui.register
import ly.img.engine.AssetTransformPreset
import ly.img.engine.ContentFillMode
import ly.img.engine.DesignBlock
import ly.img.engine.DesignBlockType
import ly.img.engine.DesignUnit
import ly.img.engine.Engine

/**
 * Register events related to Crop.
 * @param engine Lambda returning the engine instance
 * @param block Lambda returning the block instance
 */
@Suppress("NAME_SHADOWING")
fun EventsHandler.cropEvents(
    engine: () -> Engine,
    block: () -> DesignBlock,
    bewarePageState: suspend (wrap: suspend () -> Unit) -> Unit,
) {
    val engine by inject(engine)
    val block by inject(block)

    fun onCropRotateDegrees(
        scaleRatio: Float,
        angle: Float,
        addUndo: Boolean = true,
    ) {
        val cropRotationRadians = angle * (Math.PI.toFloat() / 180f)
        engine.block.setCropRotation(block, cropRotationRadians)
        val contentFillMode = engine.block.getContentFillMode(block)
        if (contentFillMode == ContentFillMode.CROP) {
            engine.block.adjustCropToFillFrame(block, scaleRatio)
        }
        if (addUndo) {
            engine.editor.addUndoStep()
        }
    }

    register<BlockEvent.OnResetCrop> {
        engine.block.resetCrop(block)
        if (engine.block.supportsContentFillMode(block)) {
            engine.block.setContentFillMode(block, ContentFillMode.CROP)
        }
        engine.editor.addUndoStep()
    }
    register<BlockEvent.OnFlipCropHorizontal> {
        engine.block.flipCropHorizontal(block)
        engine.editor.addUndoStep()
    }
    register<BlockEvent.OnCropRotate> {
        val normalizedDegrees = getNormalizedDegrees(engine, block, offset = -90)
        onCropRotateDegrees(it.scaleRatio, normalizedDegrees)
    }
    register<BlockEvent.OnCropStraighten> {
        val rotationDegrees = getRotationDegrees(engine, block) + it.angle
        onCropRotateDegrees(it.scaleRatio, rotationDegrees, addUndo = false)
    }

    register<BlockEvent.OnReplaceCropPreset> {
        val incomingPreset = it.wrappedAsset?.asset?.payload?.transformPreset
        if (incomingPreset is AssetTransformPreset.ContentAspectRatio &&
            !runCatching { engine.block.canRevertToOriginalRatio(block) }.getOrDefault(false)
        ) {
            return@register
        }
        val cropAsset = it.wrappedAsset?.asset
        if (cropAsset != null) {
            bewarePageState {
                val isPage = try {
                    engine.block.getType(block) == DesignBlockType.Page.key
                } catch (_: Throwable) {
                    false
                }
                engine.withTemporaryPageResizeInteraction(enable = isPage || it.applyOnAllPages) {
                    if (it.applyOnAllPages) {
                        engine.scene.getPages().forEach { page ->
                            engine.asset.defaultApplyAsset(
                                asset = cropAsset,
                                block = page,
                            )
                        }
                    } else {
                        engine.asset.defaultApplyAsset(
                            asset = cropAsset,
                            block = block,
                        )
                    }
                }
                val scene = engine.getScene()
                when (val transformPreset = it.wrappedAsset.asset.payload.transformPreset) {
                    is AssetTransformPreset.FixedSize -> {
                        engine.block.setFloat(scene, "scene/pageDimensions/width", transformPreset.width)
                        engine.block.setFloat(scene, "scene/pageDimensions/height", transformPreset.height)
                        engine.block.setFloat(scene, "scene/dpi", if (transformPreset.designUnit == DesignUnit.PIXEL) 72f else 300f)
                    }
                    is AssetTransformPreset.FreeAspectRatio,
                    is AssetTransformPreset.FixedAspectRatio,
                    -> {
                        val reference = if (it.applyOnAllPages) {
                            requireNotNull(engine.scene.getPages().firstOrNull())
                        } else {
                            block
                        }
                        // A template gives the value to each page of a spread, so it holds the size of one page.
                        val source = engine.block.getPageSlices(reference).firstOrNull() ?: reference
                        engine.block.setFloat(scene, "scene/pageDimensions/width", engine.block.getWidth(source))
                        engine.block.setFloat(scene, "scene/pageDimensions/height", engine.block.getHeight(source))
                    }
                    else -> {}
                }
                engine.editor.addUndoStep()
            }
        } else {
            Log.i("CropEventsHandler", "No crop asset provided for replacement")
        }
    }

    register<BlockEvent.OnChangeFillMode> {
        bewarePageState {
            engine.block.setContentFillMode(block, it.contentFillMode)
            engine.editor.addUndoStep()
        }
    }

    register<BlockEvent.OnChangePageSize> {
        bewarePageState resize@{
            val width = it.width
            val height = it.height
            val requestedPages = if (it.applyOnAllPages) engine.scene.getPages() else listOf(block)
            val pages = requestedPages.filter { page -> engine.isResizablePage(page) }
            if (pages.isEmpty()) return@resize

            val scene = engine.getScene()
            // No single size describes pages whose sizes differ, so the page format stays.
            if (width != null && height != null) {
                engine.block.setFloat(scene, "scene/pageDimensions/width", width)
                engine.block.setFloat(scene, "scene/pageDimensions/height", height)
            }
            engine.scene.setDesignUnit(it.unit)
            it.fontUnit?.let { fontUnit -> engine.scene.setFontSizeUnit(fontUnit) }
            when (it.unit) {
                DesignUnit.INCH, DesignUnit.MILLIMETER -> {
                    engine.block.setFloat(scene, "scene/dpi", it.unitValue)
                }
                DesignUnit.PIXEL -> {
                    engine.block.setFloat(scene, "scene/pixelScaleFactor", it.unitValue)
                }
            }

            // A spread gives the size to each of its pages, and null keeps the size of each page on that side. One call
            // for all pages, because the engine checks each page of a call before it resizes one.
            engine.block.resizePageSlicesContentAware(pages, width, height)

            engine.editor.addUndoStep()
        }
    }
}

/**
 * The engine checks every block before it resizes one, so one page that it refuses stops the resize of all pages.
 * It refuses a page while the page or one of its page slices is transform locked. It does not check the resize scope
 * here, so a page without that scope stays in the resize.
 */
private fun Engine.isResizablePage(page: DesignBlock): Boolean = (listOf(page) + block.getPageSlices(page)).none {
    block.isTransformLocked(it)
}
