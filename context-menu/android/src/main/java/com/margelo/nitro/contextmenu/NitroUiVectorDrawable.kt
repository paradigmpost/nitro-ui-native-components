package com.margelo.nitro.contextmenu

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser
import java.io.InputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

// Reads an Android vector drawable from its XML source and draws it with android.graphics. Only a
// development build needs it: Metro serves the icon as a file there, not as a resource.

/** A file that is not an Android vector drawable, or is one we cannot draw. */
internal class NitroUiVectorUnsupported(
  reason: String,
) : RuntimeException(reason)

internal sealed interface NitroUiVectorNode

internal class NitroUiVectorPath(
  val pathData: String,
  /** ARGB to fill with; a fully transparent value means "no fill". */
  val fillColor: Int,
  val fillAlpha: Float,
  /** ARGB to stroke with; a fully transparent value means "no stroke". */
  val strokeColor: Int,
  val strokeAlpha: Float,
  val strokeWidth: Float,
  val strokeLineCap: String,
  val strokeLineJoin: String,
  val strokeMiterLimit: Float,
  val fillType: String,
  val trimPathStart: Float,
  val trimPathEnd: Float,
  val trimPathOffset: Float,
) : NitroUiVectorNode

internal class NitroUiVectorGroup(
  val rotation: Float,
  val pivotX: Float,
  val pivotY: Float,
  val scaleX: Float,
  val scaleY: Float,
  val translationX: Float,
  val translationY: Float,
  val clipPathData: MutableList<String> = mutableListOf(),
  val children: MutableList<NitroUiVectorNode> = mutableListOf(),
) : NitroUiVectorNode

internal class NitroUiVectorDrawable(
  val widthDp: Float,
  val heightDp: Float,
  val viewportWidth: Float,
  val viewportHeight: Float,
  val roots: List<NitroUiVectorNode>,
  /** How many `<path>` elements the file has. */
  val nodeCount: Int,
) {
  /** Parsed path data, by string. Filled on the main thread, where the glyphs draw. */
  private val paths = HashMap<String, Path>()

  fun path(data: String): Path = paths.getOrPut(data) { PathParser.createPathFromPathData(data) }

  /** A drawable of this vector, [density] px per dp. Each caller gets its own: a drawable has state. */
  fun toDrawable(density: Float): Drawable = NitroUiVectorGlyph(this, density)
}

/**
 * Draws a [NitroUiVectorDrawable] scaled from its viewport into the bounds, as the platform's
 * `VectorDrawable` does: a group translates, rotates and scales about its pivot, and clips its
 * paths to its clip paths. Tinted through [setColorFilter], which replaces every path's colour.
 */
internal class NitroUiVectorGlyph(
  private val vector: NitroUiVectorDrawable,
  private val density: Float,
) : Drawable() {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val matrix = Matrix()
  private val trimmed = Path()
  private var alphaValue = 255
  private var filter: ColorFilter? = null

  override fun getIntrinsicWidth(): Int = (vector.widthDp * density).toInt()

  override fun getIntrinsicHeight(): Int = (vector.heightDp * density).toInt()

  override fun draw(canvas: Canvas) {
    val bounds = bounds
    if (bounds.isEmpty) return
    val save = canvas.save()
    canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
    canvas.scale(bounds.width() / vector.viewportWidth, bounds.height() / vector.viewportHeight)
    for (node in vector.roots) drawNode(canvas, node)
    canvas.restoreToCount(save)
  }

  private fun drawNode(canvas: Canvas, node: NitroUiVectorNode) {
    when (node) {
      is NitroUiVectorGroup -> {
        val save = canvas.save()
        matrix.reset()
        matrix.postTranslate(-node.pivotX, -node.pivotY)
        matrix.postScale(node.scaleX, node.scaleY)
        matrix.postRotate(node.rotation, 0f, 0f)
        matrix.postTranslate(node.translationX + node.pivotX, node.translationY + node.pivotY)
        canvas.concat(matrix)
        for (clip in node.clipPathData) canvas.clipPath(vector.path(clip))
        for (child in node.children) drawNode(canvas, child)
        canvas.restoreToCount(save)
      }
      is NitroUiVectorPath -> drawPath(canvas, node)
    }
  }

  private fun drawPath(canvas: Canvas, node: NitroUiVectorPath) {
    var path = vector.path(node.pathData)
    if (node.trimPathStart != 0f || node.trimPathEnd != 1f) {
      path = trim(path, node)
    }
    path.fillType =
      if (node.fillType.equals("evenOdd", ignoreCase = true)) Path.FillType.EVEN_ODD else Path.FillType.WINDING
    paint.colorFilter = filter
    if (alphaOf(node.fillColor) != 0) {
      paint.style = Paint.Style.FILL
      paint.color = node.fillColor
      paint.alpha = (alphaOf(node.fillColor) * node.fillAlpha * alphaValue / 255f).toInt().coerceIn(0, 255)
      canvas.drawPath(path, paint)
    }
    if (node.strokeWidth > 0f && alphaOf(node.strokeColor) != 0) {
      paint.style = Paint.Style.STROKE
      paint.color = node.strokeColor
      paint.alpha = (alphaOf(node.strokeColor) * node.strokeAlpha * alphaValue / 255f).toInt().coerceIn(0, 255)
      paint.strokeWidth = node.strokeWidth
      paint.strokeMiter = node.strokeMiterLimit
      paint.strokeCap =
        when (node.strokeLineCap) {
          "round" -> Paint.Cap.ROUND
          "square" -> Paint.Cap.SQUARE
          else -> Paint.Cap.BUTT
        }
      paint.strokeJoin =
        when (node.strokeLineJoin) {
          "round" -> Paint.Join.ROUND
          "bevel" -> Paint.Join.BEVEL
          else -> Paint.Join.MITER
        }
      canvas.drawPath(path, paint)
    }
  }

  /** The part of [path] between the trim fractions, shifted by the offset, as the platform trims. */
  private fun trim(path: Path, node: NitroUiVectorPath): Path {
    trimmed.reset()
    val measure = PathMeasure(path, false)
    val length = measure.length
    if (length <= 0f) return trimmed
    var start = ((node.trimPathStart + node.trimPathOffset) % 1f) * length
    var end = ((node.trimPathEnd + node.trimPathOffset) % 1f) * length
    if (node.trimPathEnd + node.trimPathOffset == 1f) end = length
    if (start < 0f) start += length
    if (end < 0f) end += length
    if (start > end) {
      measure.getSegment(start, length, trimmed, true)
      measure.getSegment(0f, end, trimmed, true)
    } else {
      measure.getSegment(start, end, trimmed, true)
    }
    return trimmed
  }

  override fun setAlpha(alpha: Int) {
    alphaValue = alpha
    invalidateSelf()
  }

  override fun getAlpha(): Int = alphaValue

  override fun setColorFilter(colorFilter: ColorFilter?) {
    filter = colorFilter
    invalidateSelf()
  }

  override fun getColorFilter(): ColorFilter? = filter

  @Deprecated("Deprecated in Java")
  override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Opaque black — the fill `aapt` gives a path whose colour it cannot read. */
internal const val OPAQUE_BLACK: Int = -0x1000000 // 0xFF000000

internal const val TRANSPARENT: Int = 0

internal fun alphaOf(
  argb: Int,
): Int = (argb ushr 24) and 0xFF

/**
 * [read] throws [NitroUiVectorUnsupported] for a file that is not a vector drawable, is
 * truncated, or uses a feature this parser does not implement.
 */
internal object NitroUiVectorDrawableReader {
  private const val TAG_VECTOR = "vector"
  private const val TAG_GROUP = "group"
  private const val TAG_PATH = "path"
  private const val TAG_CLIP_PATH = "clip-path"

  /**
   * A gradient fill arrives as an `<aapt:attr>` wrapping a `<gradient>`. It is refused rather
   * than drawn as one flat colour.
   */
  private const val TAG_GRADIENT = "gradient"
  private const val TAG_AAPT_ATTR = "attr"

  fun read(source: InputStream): NitroUiVectorDrawable {
    val factory =
      SAXParserFactory.newInstance().apply {
        // Not namespace-aware, so attribute names keep the prefix as written; [attributesOf]
        // strips it.
        isNamespaceAware = false
        // The bytes come over HTTP: refuse doctypes and external entities.
        refuse("http://apache.org/xml/features/disallow-doctype-decl", true)
        refuse("http://xml.org/sax/features/external-general-entities", false)
        refuse("http://xml.org/sax/features/external-parameter-entities", false)
      }
    val handler = VectorHandler()
    try {
      factory.newSAXParser().parse(InputSource(source), handler)
    } catch (unsupported: NitroUiVectorUnsupported) {
      throw unsupported
    } catch (malformed: Exception) {
      // A refusal thrown inside the handler comes back wrapped by SAX; unwrap it so the
      // developer sees the real reason.
      val wrapped = generateSequence<Throwable>(malformed) { it.cause }
        .firstOrNull { it is NitroUiVectorUnsupported }
      if (wrapped != null) {
        throw wrapped
      }
      throw NitroUiVectorUnsupported(
        "is not a well-formed Android vector drawable " +
          "(${malformed.message?.lineSequence()?.firstOrNull() ?: malformed.javaClass.simpleName})",
      )
    }
    return handler.result()
  }

  private fun SAXParserFactory.refuse(
    feature: String,
    enabled: Boolean,
  ) {
    try {
      setFeature(feature, enabled)
    } catch (_: Exception) {
      // Not every SAX implementation knows every feature; that is not worth failing over.
    }
  }

  private class VectorHandler : DefaultHandler() {
    private var widthDp = Float.NaN
    private var heightDp = Float.NaN
    private var viewportWidth = Float.NaN
    private var viewportHeight = Float.NaN
    private var seenRoot = false
    private var nodeCount = 0

    /** The group being filled. The outermost one is not an element: it is the file. */
    private val stack = ArrayDeque<NitroUiVectorGroup>()

    init {
      stack.addLast(NitroUiVectorGroup(0f, 0f, 0f, 1f, 1f, 0f, 0f))
    }

    override fun startElement(
      uri: String?,
      localName: String?,
      qName: String?,
      attributes: Attributes?,
    ) {
      // A prefix is a namespace declaration, not part of an element's meaning.
      when (qName?.substringAfter(':')) {
        TAG_VECTOR -> {
          if (seenRoot) {
            throw NitroUiVectorUnsupported("has more than one <vector> element")
          }
          seenRoot = true
          val attrs = attributesOf(attributes)
          widthDp = attrs.float("width")
          heightDp = attrs.float("height")
          viewportWidth = attrs.float("viewportWidth")
          viewportHeight = attrs.float("viewportHeight")
        }

        TAG_GRADIENT,
        TAG_AAPT_ATTR,
        ->
          throw NitroUiVectorUnsupported(
            "uses a gradient fill, which nitro-ui does not draw in development (it draws in a release build)",
          )

        TAG_GROUP -> {
          val attrs = attributesOf(attributes)
          stack.addLast(
            NitroUiVectorGroup(
              rotation = attrs.float("rotation", 0f),
              pivotX = attrs.float("pivotX", 0f),
              pivotY = attrs.float("pivotY", 0f),
              scaleX = attrs.float("scaleX", 1f),
              scaleY = attrs.float("scaleY", 1f),
              translationX = attrs.float("translateX", 0f),
              translationY = attrs.float("translateY", 0f),
            ),
          )
        }

        TAG_PATH -> {
          val attrs = attributesOf(attributes)
          val pathData = attrs.string("pathData")
          if (pathData.isNullOrEmpty()) {
            throw NitroUiVectorUnsupported("has a <path> with no android:pathData")
          }
          nodeCount += 1
          stack.last().children.add(
            NitroUiVectorPath(
              pathData = pathData,
              fillColor = parseFillColor(attrs.string("fillColor")),
              fillAlpha = attrs.float("fillAlpha", attrs.float("fillColorAlpha", 1f)),
              strokeColor = parseColor(attrs.string("strokeColor")) ?: TRANSPARENT,
              strokeAlpha = attrs.float("strokeAlpha", attrs.float("strokeColorAlpha", 1f)),
              strokeWidth = attrs.float("strokeWidth", 0f),
              strokeLineCap = attrs.string("strokeLineCap") ?: "butt",
              strokeLineJoin = attrs.string("strokeLineJoin") ?: "miter",
              strokeMiterLimit = attrs.float("strokeMiterLimit", 4f),
              fillType = attrs.string("fillType") ?: "nonZero",
              trimPathStart = attrs.float("trimPathStart", 0f),
              trimPathEnd = attrs.float("trimPathEnd", 1f),
              trimPathOffset = attrs.float("trimPathOffset", 0f),
            ),
          )
        }

        TAG_CLIP_PATH ->
          attributesOf(attributes).string("pathData")?.let { clip ->
            stack.last().clipPathData.add(clip)
          }

        else -> {
          // Unknown elements are ignored, as the platform does.
        }
      }
    }

    override fun endElement(
      uri: String?,
      localName: String?,
      qName: String?,
    ) {
      if (qName?.substringAfter(':') == TAG_GROUP && stack.size > 1) {
        // Pop first, then attach. `stack.last().children.add(stack.removeLast())` evaluates
        // the receiver first, while the closing group is still on top, and adds it to itself.
        val closing = stack.removeLast()
        stack.last().children.add(closing)
      }
    }

    fun result(): NitroUiVectorDrawable {
      if (!seenRoot) {
        throw NitroUiVectorUnsupported("has no <vector> element")
      }
      // An empty `<vector>` is not an icon; the caller must not reserve a slot for it.
      if (nodeCount == 0) {
        throw NitroUiVectorUnsupported("has no <path> to draw")
      }
      // A hand-edited file can omit a size; fall back to the viewport, then to 24.
      val width = firstOf(widthDp, viewportWidth, 24f)
      val height = firstOf(heightDp, viewportHeight, 24f)
      // The viewport is the coordinate space of the path data; without one nothing scales.
      val viewportW = firstOf(viewportWidth, width, 0f)
      val viewportH = firstOf(viewportHeight, height, 0f)
      if (viewportW <= 0f || viewportH <= 0f) {
        throw NitroUiVectorUnsupported("has no viewport to scale its paths from")
      }
      return NitroUiVectorDrawable(
        widthDp = width,
        heightDp = height,
        viewportWidth = viewportW,
        viewportHeight = viewportH,
        roots = stack.first().children.toList(),
        nodeCount = nodeCount,
      )
    }
  }

  /** An element's attributes, with the namespace prefix taken off the names. */
  private class AttributesMap(
    private val values: Map<String, String>,
  ) {
    fun string(name: String): String? = values[name]?.takeIf { it.isNotEmpty() }

    /**
     * A number with its unit removed. `px` reads as `dp`: the control sets the icon's size, so
     * a size here only decides the aspect ratio.
     */
    fun float(
      name: String,
      default: Float = Float.NaN,
    ): Float =
      values[name]
        ?.trim()
        ?.removeSuffix("dp")
        ?.removeSuffix("dip")
        ?.removeSuffix("px")
        ?.removeSuffix("sp")
        ?.trim()
        ?.toFloatOrNull()
        ?: default
  }

  private fun attributesOf(attributes: Attributes?): AttributesMap {
    val values = HashMap<String, String>(attributes?.length ?: 0)
    if (attributes != null) {
      for (index in 0 until attributes.length) {
        val name = attributes.getQName(index).substringAfter(':')
        // First wins, so a stray `foo:fillColor` cannot override `android:fillColor`.
        if (!values.containsKey(name)) {
          attributes.getValue(index)?.let { values[name] = it }
        }
      }
    }
    return AttributesMap(values)
  }

  /** No colour means no fill. A resource reference cannot be resolved here and reads as opaque. */
  private fun parseFillColor(
    value: String?,
  ): Int =
    parseColor(value)
      ?: if (isResourceReference(value)) OPAQUE_BLACK else TRANSPARENT

  /** `@android:color/white`, `@color/brand`, `?attr/colorControlNormal`. */
  private fun isResourceReference(value: String?): Boolean =
    value != null && (value.startsWith('@') || value.startsWith('?'))

  /**
   * A `#RGB`, `#ARGB`, `#RRGGBB` or `#AARRGGBB` literal as ARGB, or `null` for anything else.
   * Only the alpha matters to callers: the glyph is tinted afterwards, which replaces the RGB.
   */
  internal fun parseColor(value: String?): Int? {
    if (value == null || value.length < 4 || value[0] != '#') {
      return null
    }
    val digits = value.substring(1)
    val parsed = digits.toLongOrNull(radix = 16) ?: return null
    if (parsed < 0) {
      return null
    }
    // Shift each channel separately: `or` and `shl` are infix calls with one precedence,
    // evaluated left to right, so an unparenthesised chain shifts the accumulator.
    val red = expandNibble(parsed, 2) shl 16
    val green = expandNibble(parsed, 1) shl 8
    val blue = expandNibble(parsed, 0)
    return when (digits.length) {
      // #RGB and #ARGB, each digit doubled into its channel.
      3 -> OPAQUE_BLACK or red or green or blue
      4 -> (expandNibble(parsed, 3) shl 24) or red or green or blue
      6 -> OPAQUE_BLACK or parsed.toInt()
      8 -> parsed.toInt()
      else -> null
    }
  }

  /** One hex digit as `0xDD`, the way `#RGB` stands for `#RRGGBB`. */
  private fun expandNibble(
    value: Long,
    position: Int,
  ): Int =
    (((value shr (position * 4)) and 0xFL) * 0x11).toInt()

  private fun firstOf(
    first: Float,
    second: Float,
    third: Float,
  ): Float =
    when {
      !first.isNaN() -> first
      !second.isNaN() -> second
      else -> third
    }
}
