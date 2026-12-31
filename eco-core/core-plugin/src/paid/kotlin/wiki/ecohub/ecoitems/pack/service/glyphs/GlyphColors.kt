package wiki.ecohub.ecoitems.pack.service.glyphs

import wiki.ecohub.ecoitems.glyphs.service.GlyphAnimation

private const val NO_LOOP_FLAG = 0x80
private const val FRAME_COUNT_SHIFT = 4
private const val RED_MARKER = 0xFE
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
/**
 * The "magic" text colors that mark animated glyph frames for the shader:
 * R is always 0xFE, G encodes the loop flag and fps, B encodes the frame
 * index and total frame count.
 */
object GlyphColors {
    fun greenChannel(animation: GlyphAnimation): Int =
        (if (animation.loop) 0 else NO_LOOP_FLAG) or animation.fps

    fun blueChannel(animation: GlyphAnimation, frameIndex: Int): Int =
        frameIndex or (animation.frames - 1 shl FRAME_COUNT_SHIFT)

    /** The full RGB for a frame, e.g. 0xFE1050. */
    fun rgb(animation: GlyphAnimation, frameIndex: Int): Int =
        RED_MARKER shl RED_SHIFT or (greenChannel(animation) shl GREEN_SHIFT) or blueChannel(animation, frameIndex)
}
