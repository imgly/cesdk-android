package ly.img.editor.base.ui.handler

import ly.img.editor.base.engine.getSmallerSide
import ly.img.editor.base.ui.BlockEvent.OnChangePolygonCornerRadius
import ly.img.editor.base.ui.BlockEvent.OnChangePolygonSides
import ly.img.editor.base.ui.BlockEvent.OnChangeRectCornerRadius
import ly.img.editor.base.ui.BlockEvent.OnChangeStarInnerDiameter
import ly.img.editor.base.ui.BlockEvent.OnChangeStarPoints
import ly.img.editor.core.ui.EventsHandler
import ly.img.editor.core.ui.inject
import ly.img.editor.core.ui.register
import ly.img.engine.DesignBlock
import ly.img.engine.Engine

@Suppress("NAME_SHADOWING")
fun EventsHandler.shapeOptionEvents(
    engine: () -> Engine,
    block: () -> DesignBlock,
) {
    val engine by inject(engine)
    val block by inject(block)

    register<OnChangeStarInnerDiameter> {
        engine.block.setFloat(checkNotNull(engine.block.getShape(block)), "shape/star/innerDiameter", it.diameter)
    }
    register<OnChangeStarPoints> {
        engine.block.setInt(checkNotNull(engine.block.getShape(block)), "shape/star/points", it.points.toInt())
    }
    register<OnChangePolygonSides> {
        engine.block.setInt(checkNotNull(engine.block.getShape(block)), "shape/polygon/sides", it.sides.toInt())
    }
    register<OnChangePolygonCornerRadius> {
        engine.block.setFloat(
            checkNotNull(engine.block.getShape(block)),
            "shape/polygon/cornerRadius",
            it.sides * engine.block.getSmallerSide(block) / 2f,
        )
    }

    register<OnChangeRectCornerRadius> {
        val shape = checkNotNull(engine.block.getShape(block))
        val maxRadius = engine.block.getSmallerSide(block) / 2f
        engine.block.setFloat(shape, "shape/rect/cornerRadiusTL", it.topLeft * maxRadius)
        engine.block.setFloat(shape, "shape/rect/cornerRadiusTR", it.topRight * maxRadius)
        engine.block.setFloat(shape, "shape/rect/cornerRadiusBL", it.bottomLeft * maxRadius)
        engine.block.setFloat(shape, "shape/rect/cornerRadiusBR", it.bottomRight * maxRadius)
    }
}
