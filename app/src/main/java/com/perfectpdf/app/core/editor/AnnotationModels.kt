package com.perfectpdf.app.core.editor

import org.json.JSONArray
import org.json.JSONObject

enum class AnnotationType {
    HIGHLIGHT,
    UNDERLINE,
    STRIKEOUT,
    INK,
    SHAPE,
    NOTE,
    TEXT_BOX,
    WHITEOUT,
    IMAGE,
    SIGNATURE
}

enum class ShapeKind {
    RECTANGLE,
    CIRCLE,
    LINE,
    ARROW
}

enum class TextAlignKind {
    LEFT,
    CENTER,
    RIGHT
}

enum class TextFontKind {
    SANS,
    SERIF,
    MONO
}

data class PointNorm(val x: Float, val y: Float)

/**
 * Resolution-independent annotation payload stored in Room using normalized [0f..1f] page coordinates.
 */
data class AnnotationPayload(
    val points: List<PointNorm> = emptyList(),
    val left: Float = 0.2f,
    val top: Float = 0.2f,
    val width: Float = 0.35f,
    val height: Float = 0.08f,
    val colorArgb: Long = 0xFFFFEB3BL,
    val alpha: Float = 1f,
    val strokeWidthNorm: Float = 0.006f,
    val shapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val text: String = "",
    val fontSizeSp: Float = 14f,
    val textFont: TextFontKind = TextFontKind.SANS,
    val textAlign: TextAlignKind = TextAlignKind.LEFT,
    val bgColorArgb: Long = 0xFFFFFFFFL,
    val assetPath: String = "",
    val rotationDeg: Float = 0f
) {
    fun toJson(): String {
        val obj = JSONObject()
        val pts = JSONArray()
        points.forEach { p ->
            pts.put(JSONObject().put("x", p.x.toDouble()).put("y", p.y.toDouble()))
        }
        obj.put("points", pts)
        obj.put("left", left.toDouble())
        obj.put("top", top.toDouble())
        obj.put("width", width.toDouble())
        obj.put("height", height.toDouble())
        obj.put("colorArgb", colorArgb)
        obj.put("alpha", alpha.toDouble())
        obj.put("strokeWidthNorm", strokeWidthNorm.toDouble())
        obj.put("shapeKind", shapeKind.name)
        obj.put("text", text)
        obj.put("fontSizeSp", fontSizeSp.toDouble())
        obj.put("textFont", textFont.name)
        obj.put("textAlign", textAlign.name)
        obj.put("bgColorArgb", bgColorArgb)
        obj.put("assetPath", assetPath)
        obj.put("rotationDeg", rotationDeg.toDouble())
        return obj.toString()
    }

    companion object {
        fun fromJson(raw: String): AnnotationPayload = runCatching {
            val obj = JSONObject(raw)
            val ptsArr = obj.optJSONArray("points") ?: JSONArray()
            val pts = buildList(ptsArr.length()) {
                for (i in 0 until ptsArr.length()) {
                    val p = ptsArr.optJSONObject(i) ?: continue
                    add(PointNorm(p.optDouble("x", 0.0).toFloat(), p.optDouble("y", 0.0).toFloat()))
                }
            }
            AnnotationPayload(
                points = pts,
                left = obj.optDouble("left", 0.2).toFloat(),
                top = obj.optDouble("top", 0.2).toFloat(),
                width = obj.optDouble("width", 0.35).toFloat(),
                height = obj.optDouble("height", 0.08).toFloat(),
                colorArgb = obj.optLong("colorArgb", 0xFFFFEB3BL),
                alpha = obj.optDouble("alpha", 1.0).toFloat(),
                strokeWidthNorm = obj.optDouble("strokeWidthNorm", 0.006).toFloat(),
                shapeKind = runCatching { ShapeKind.valueOf(obj.optString("shapeKind")) }.getOrDefault(ShapeKind.RECTANGLE),
                text = obj.optString("text", ""),
                fontSizeSp = obj.optDouble("fontSizeSp", 14.0).toFloat(),
                textFont = runCatching { TextFontKind.valueOf(obj.optString("textFont")) }.getOrDefault(TextFontKind.SANS),
                textAlign = runCatching { TextAlignKind.valueOf(obj.optString("textAlign")) }.getOrDefault(TextAlignKind.LEFT),
                bgColorArgb = obj.optLong("bgColorArgb", 0xFFFFFFFFL),
                assetPath = obj.optString("assetPath", ""),
                rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat()
            )
        }.getOrDefault(AnnotationPayload())
    }
}

data class PageAnnotation(
    val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val type: AnnotationType,
    val payload: AnnotationPayload
)

/**
 * Pure coordinate mapper between normalized [0..1] top-left screen coordinates and PDF bottom-left coordinates.
 */
object PdfCoordMapper {
    fun toPdfX(normX: Float, pageWidthPt: Float): Float = normX * pageWidthPt
    fun toPdfY(normY: Float, pageHeightPt: Float): Float = (1f - normY) * pageHeightPt
    fun toPdfRect(
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        pageWidthPt: Float,
        pageHeightPt: Float
    ): FloatArray {
        val x = left * pageWidthPt
        val w = width * pageWidthPt
        val h = height * pageHeightPt
        val y = (1f - (top + height)) * pageHeightPt
        return floatArrayOf(x, y, w, h)
    }
}
