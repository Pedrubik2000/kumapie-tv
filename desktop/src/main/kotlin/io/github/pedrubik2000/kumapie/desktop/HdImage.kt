package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.awt.Rectangle
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent

object HdImage {
    class Frame(val image: ImageBitmap, val at: Rectangle)

    var frame by mutableStateOf<Frame?>(null)
        private set
    var over by mutableStateOf(false)
        internal set
    var hand by mutableStateOf(false)
        private set

    fun take(bgra: ByteArray, at: Rectangle) {
        val info = org.jetbrains.skia.ImageInfo(at.width, at.height, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.PREMUL)
        val image = org.jetbrains.skia.Image.makeRaster(info, bgra, at.width * 4).toComposeImageBitmap()
        javax.swing.SwingUtilities.invokeLater { frame = Frame(image, at) }
    }

    fun clear() = javax.swing.SwingUtilities.invokeLater { frame = null; over = false }

    fun cursor(type: Int) { hand = type == CURSOR_HAND }

    fun forward(e: java.awt.event.InputEvent, x: Int, y: Int) {
        val src = Hd.pc.popupEventSource() ?: return
        when (e) {
            is MouseWheelEvent -> Hd.pc.popupWheel(MouseWheelEvent(src, e.id, e.`when`, e.modifiersEx, x, y, 0, 0, e.clickCount, false, e.scrollType, e.scrollAmount, e.wheelRotation, e.preciseWheelRotation))
            is MouseEvent -> Hd.pc.popupMouse(MouseEvent(src, e.id, e.`when`, e.modifiersEx, x, y, e.clickCount, false, e.button))
        }
    }

    fun key(e: java.awt.event.KeyEvent) {
        val src = Hd.pc.popupEventSource() ?: return
        Hd.pc.popupKey(java.awt.event.KeyEvent(src, e.id, e.`when`, e.modifiersEx, e.keyCode, e.keyChar, e.keyLocation))
    }

    private const val CURSOR_HAND = 2
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun HdImageOverlay(density: Float) {
    val f = HdImage.frame?.takeIf { Hd.showing } ?: return
    fun send(e: androidx.compose.ui.input.pointer.PointerEvent) {
        val awt = e.awtEventOrNull ?: return
        val p = e.changes.first().position
        HdImage.forward(awt, f.at.x + p.x.toInt(), f.at.y + p.y.toInt())
    }
    Image(f.image, null, Modifier.offset { IntOffset((f.at.x * density).toInt(), (f.at.y * density).toInt()) }
        .size((f.at.width / density).dp, (f.at.height / density).dp)
        .pointerHoverIcon(if (HdImage.hand) PointerIcon.Hand else PointerIcon.Default)
        .onPointerEvent(PointerEventType.Enter) { HdImage.over = true; send(it) }
        .onPointerEvent(PointerEventType.Exit) { HdImage.over = false; send(it) }
        .onPointerEvent(PointerEventType.Move) { send(it) }
        .onPointerEvent(PointerEventType.Press) { send(it) }
        .onPointerEvent(PointerEventType.Release) { send(it) }
        .onPointerEvent(PointerEventType.Scroll) { send(it) })
}
