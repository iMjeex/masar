package com.imjeex.masar.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.ActionMode
import android.view.GestureDetector
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import com.imjeex.masar.data.MARKER
import com.imjeex.masar.data.Highlight

/** What the user picked from the selection menu. */
sealed class SelAction {
    data object Mark : SelAction()
    data object DeleteHighlight : SelAction()
    data object Pin : SelAction()
    data object Vocab : SelAction()
    data object Unpin : SelAction()
    data object Note : SelAction()
}

/**
 * A selectable text page that draws highlights and the reading "nail".
 */
@SuppressLint("ViewConstructor")
class PageTextView(ctx: Context) : TextView(ctx) {
    var fills: List<Highlight> = emptyList()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()
    var pinOffset: Int = -1
    var hasPin: Boolean = false
    private val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = NAIL }

    var onSelection: (start: Int, end: Int, action: SelAction) -> Unit = { _, _, _ -> }
    var onTapAt: (offset: Int) -> Unit = {}

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (hasSelection()) return false
            onTapAt(getOffsetForPosition(e.x, e.y)); return false
        }
    })

    init {
        setTextIsSelectable(true)
        // Android 15 measures text views by new rules; the page cutter uses the plain ones, and both must agree
        isElegantTextHeight = false
        if (android.os.Build.VERSION.SDK_INT >= 35) { setUseBoundsForWidth(false); setShiftDrawingOffsetForStartOverhang(false) }
        if (android.os.Build.VERSION.SDK_INT >= 28) isFallbackLineSpacing = true
        gravity = Gravity.TOP or Gravity.START
        textDirection = View.TEXT_DIRECTION_ANY_RTL
        // line after line, like the page cutter: a slice then breaks exactly where the whole page did
        breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
        customSelectionActionModeCallback = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean { fill(menu); return true }
            // rebuilt whenever the selection changes, so "delete highlight" shows as soon as the selection touches one
            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean { fill(menu); return true }
            private fun fill(menu: Menu) {
                for (id in listOf(100, 200, 201, 202, 203, 204)) menu.removeItem(id)
                // The phone's toolbar fits about three items; the rest go under ⋮.
                // An Arabic reader reads it from the right, so the nail must be the rightmost item.
                val rtlBar = android.content.res.Resources.getSystem().configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
                val (pinOrder, hlOrder) = if (rtlBar) 0 to 1 else 1 to 0
                // Pressing on the nail's own line offers to remove it, in the nail's place, so it is never hidden under ⋮
                if (selectionNearPin()) menu.add(Menu.NONE, 203, pinOrder, "شيل المسمار")
                else menu.add(Menu.NONE, 200, pinOrder, "مسمار هنا")
                if (selectionHitsHighlight()) menu.add(Menu.NONE, 204, hlOrder, "احذف التظليل")
                else menu.add(Menu.NONE, 100, hlOrder, "ظلّل")
                if (hasPin && !selectionNearPin()) menu.add(Menu.NONE, 203, 20, "شيل المسمار")
                menu.add(Menu.NONE, 201, 21, "ملاحظة")
                menu.add(Menu.NONE, 202, 22, "مفردة")
            }
            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                val s = selectionStart.coerceAtMost(selectionEnd); val e = selectionStart.coerceAtLeast(selectionEnd)
                val a = when (item.itemId) {
                    100 -> SelAction.Mark
                    204 -> SelAction.DeleteHighlight
                    200 -> SelAction.Pin
                    201 -> SelAction.Note
                    202 -> SelAction.Vocab
                    203 -> SelAction.Unpin
                    else -> return false
                }
                onSelection(s, e, a); mode.finish(); return true
            }
            override fun onDestroyActionMode(mode: ActionMode) {}
        }
    }

    /** Marker mode: a finger stroke over a line highlights it, no long press or handles. */
    var markerMode: Boolean = false
    /** Nail mode: the next touch drops the nail at the start of the line touched. */
    var pinMode: Boolean = false
    var onPinAt: (offset: Int) -> Unit = {}
    private var mStartLine = -1; private var mStartX = 0f; private var mStartY = 0f; private var mMoved = false
    /** The live stroke, in this view's offsets, drawn like a highlight until the finger lifts. */
    private var preview: IntRange? = null

    private fun lineAt(y: Float): Int {
        val l = layout ?: return -1
        return l.getLineForVertical((y - totalPaddingTop + scrollY).toInt().coerceAtLeast(0))
    }
    private fun offsetOn(line: Int, x: Float): Int = layout?.getOffsetForHorizontal(line, x - totalPaddingLeft + scrollX) ?: 0
    private fun wordStart(i0: Int): Int { var i = i0.coerceIn(0, text.length); while (i > 0 && !text[i - 1].isWhitespace()) i--; return i }
    private fun wordEnd(i0: Int): Int { var i = i0.coerceIn(0, text.length); while (i < text.length && !text[i].isWhitespace()) i++; return i }

    /**
     * The stroke's range. It stays on the line where the finger landed, however the finger wanders, and moves to
     * another line only when the finger has clearly gone most of a line up or down. Ends snap to whole words.
     */
    private fun strokeRange(x: Float, y: Float): IntRange? {
        val l = layout ?: return null
        if (mStartLine < 0) return null
        val lineH = (l.getLineBottom(mStartLine) - l.getLineTop(mStartLine)).toFloat()
        val dy = y - mStartY
        val endLine = if (kotlin.math.abs(dy) < lineH * 0.85f) mStartLine else lineAt(y).coerceIn(0, l.lineCount - 1)
        val a = offsetOn(mStartLine, mStartX); val b = offsetOn(endLine, x)
        val s = wordStart(minOf(a, b)); val e = wordEnd(maxOf(a, b))
        return if (e > s) s until e else null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (pinMode && layout != null) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) { mStartX = event.x; mStartY = event.y }
            // a swipe is not the touch that chooses the line
            val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
            if (event.actionMasked == MotionEvent.ACTION_UP && kotlin.math.hypot(event.x - mStartX, event.y - mStartY) <= slop * 2) {
                val l = layout!!.getLineForVertical((event.y - totalPaddingTop + scrollY).toInt().coerceAtLeast(0))
                onPinAt(layout!!.getLineStart(l))
            }
            return true
        }
        if (markerMode && layout != null) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    mStartLine = lineAt(event.y); mStartX = event.x; mStartY = event.y; mMoved = false; preview = null
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!mMoved && kotlin.math.abs(event.x - mStartX) + kotlin.math.abs(event.y - mStartY) > 14f) mMoved = true
                    if (mMoved) { preview = strokeRange(event.x, event.y); invalidate() }
                }
                MotionEvent.ACTION_UP -> {
                    val r = if (mMoved) strokeRange(event.x, event.y) else null
                    preview = null; invalidate()
                    if (r != null) onSelection(r.first, r.last + 1, SelAction.Mark)
                    else onTapAt(getOffsetForPosition(event.x, event.y))
                    mStartLine = -1
                }
                MotionEvent.ACTION_CANCEL -> { preview = null; mStartLine = -1; invalidate() }
            }
            return true
        }
        gestures.onTouchEvent(event)
        return super.onTouchEvent(event)
    }

    /** The sentence the voice is saying, tinted. */
    var spoken: IntRange? = null
        set(v) { if (field != v) { field = v; invalidate() } }

    private var shown: List<Any?>? = null
    private var allHighlights: List<Highlight> = emptyList()

    /** Fresh highlights of this slice (chunk offsets), read straight from the store when the menu opens. */
    var highlightsNow: (() -> List<Highlight>)? = null
    /** The selection is on the nail's line (or the one next to it). */
    fun selectionNearPin(): Boolean {
        val l = layout ?: return false
        if (pinOffset < 0 || pinOffset > text.length) return false
        val a = l.getLineForOffset(minOf(selectionStart.coerceAtLeast(0), text.length))
        return kotlin.math.abs(a - l.getLineForOffset(pinOffset)) <= 1
    }

    private fun selectionHitsHighlight(): Boolean {
        val list = highlightsNow?.invoke() ?: allHighlights
        val a = minOf(selectionStart, selectionEnd); val b = maxOf(selectionStart, selectionEnd)
        return list.any { it.start < maxOf(b, a + 1) && it.end > a }
    }

    /**
     * Shows the page. Does nothing when nothing changed: setting the text again would clear the user's
     * selection and close the long-press menu a moment after it opens.
     */
    fun show(text: String, hls: List<Highlight>, pin: Int, face: Typeface, sizeSp: Float, spacing: Float, color: Int,
             justify: Boolean = false, runsOn: Boolean = false, width: Int = 0) {
        val key = listOf(text, hls.map { listOf(it.id, it.start, it.end) }, pin, face, sizeSp, spacing, color, justify, runsOn, width)
        if (key == shown) return
        shown = key
        allHighlights = hls
        val sp = SpannableString(text)
        // One style only: a fluorescent fill. On a dark page the words under it turn dark so they stay readable.
        val lightText = android.graphics.Color.luminance(color) > 0.5f
        if (lightText) for (h in hls) {
            val s = h.start.coerceIn(0, text.length); val e = h.end.coerceIn(s, text.length)
            if (s < e) sp.setSpan(ForegroundColorSpan(0xFF1A1A1A.toInt()), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        fills = hls
        pinOffset = pin
        typeface = face
        textSize = sizeSp
        setLineSpacing(0f, spacing)
        setTextColor(color)
        if (justify && width > 0) justifyLines(sp, width, spacing, runsOn)
        setText(sp, BufferType.SPANNABLE)
        invalidate()
    }

    /**
     * Stretches every full line to both margins by widening its spaces. Android's own justification is not drawn in text
     * that can be selected; widened spaces are part of the layout itself, so touches, the selection, the marker and the
     * nail all stay on their words. The breaks do not move: a stretched line has no more room for the next word than before.
     */
    private fun justifyLines(sp: SpannableString, width: Int, spacing: Float, runsOn: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < 29) return
        val l = android.text.StaticLayout.Builder.obtain(sp, 0, sp.length, paint, width).setLineSpacing(0f, spacing).setIncludePad(true)
            .setBreakStrategy(breakStrategy).setHyphenationFrequency(hyphenationFrequency)
            .apply { if (android.os.Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(true) }
            .setTextDirection(android.text.TextDirectionHeuristics.ANYRTL_LTR).build()
        for (i in 0 until l.lineCount) {
            val s = l.getLineStart(i); var e = l.getLineEnd(i)
            // the last line of a paragraph keeps its natural width, unless the paragraph goes on overleaf
            if (e == s || sp[e - 1] == '\n' || (e == sp.length && !runsOn)) continue
            while (e > s && sp[e - 1].isWhitespace()) e--
            val gaps = (s until e).count { sp[it] == ' ' }
            val room = width - l.getLineMax(i) - 1.5f
            // a line that is far from full (a very long word came next) would only get holes
            if (gaps == 0 || room <= 0f || room > width * 0.28f) continue
            sp.setSpan(Wider(room / gaps), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    @android.annotation.TargetApi(29)
    private class Wider(val by: Float) : android.text.style.MetricAffectingSpan() {
        override fun updateMeasureState(p: android.text.TextPaint) { p.wordSpacing = by }
        override fun updateDrawState(p: android.text.TextPaint) { p.wordSpacing = by }
    }

    /** Calls [f] with (line, x1, x2) for every line piece of [s, e). */
    private fun eachPiece(s0: Int, e0: Int, f: (Int, Float, Float) -> Unit) {
        val l = layout ?: return
        val s = s0.coerceIn(0, text.length); val e = e0.coerceIn(s, text.length)
        if (s == e) return
        var line = l.getLineForOffset(s); val last = l.getLineForOffset(e)
        while (line <= last) {
            val ls = maxOf(s, l.getLineStart(line)); var le = minOf(e, l.getLineEnd(line))
            while (le > ls && text[le - 1].isWhitespace()) le--
            if (le > ls) {
                val x1 = l.getPrimaryHorizontal(ls)
                val x2 = if (le >= l.getLineEnd(line)) { if (l.getParagraphDirection(line) < 0) l.getLineLeft(line) else l.getLineRight(line) }
                         else l.getPrimaryHorizontal(le)
                f(line, minOf(x1, x2), maxOf(x1, x2))
            }
            line++
        }
    }

    override fun onDraw(canvas: Canvas) {
        val lay = layout
        val pv = preview
        val voice = spoken
        if (lay != null && (fills.isNotEmpty() || pv != null || voice != null)) {
            canvas.save()
            canvas.translate(totalPaddingLeft.toFloat(), totalPaddingTop.toFloat())
            // like a marker pen: covers the letters' body, a little short of the full line, soft corners
            val asc = textSize * 0.82f; val desc = textSize * 0.42f
            val r = textSize * 0.18f
            fun paint(s0: Int, e0: Int, alpha: Int, tint: Int = MARKER) {
                fillPaint.color = (tint and 0x00FFFFFF) or (alpha shl 24)
                eachPiece(s0, e0) { line, a, b ->
                    val base = lay.getLineBaseline(line).toFloat()
                    rect.set(a - 4f, base - asc, b + 4f, base + desc)
                    canvas.drawRoundRect(rect, r, r, fillPaint)
                }
            }
            if (voice != null) paint(voice.first, voice.last + 1, 0x48, 0xFFCFA277.toInt())
            for (h in fills) paint(h.start, h.end, 0xC8)
            if (pv != null) paint(pv.first, pv.last + 1, 0x80)
            canvas.restore()
        }
        super.onDraw(canvas)
        val l = layout ?: return
        canvas.save()
        canvas.translate(totalPaddingLeft.toFloat(), totalPaddingTop.toFloat())
        if (pinOffset in 0..text.length) {
            val line = l.getLineForOffset(pinOffset)
            val base = l.getLineBaseline(line).toFloat(); val top = base - textSize * 1.05f; val bottom = base + textSize * 0.5f
            val rtl = l.getParagraphDirection(line) < 0
            val x = if (rtl) width - totalPaddingLeft - totalPaddingRight + 10f else -14f
            val dp = resources.displayMetrics.density
            canvas.drawRect(x - dp, top, x + dp, bottom, pinPaint)
            canvas.drawCircle(x, top, 3.5f * dp, pinPaint)
        }
        canvas.restore()
    }

    companion object {
        /** The nail is a warm rust red, seen on light and dark pages alike. */
        val NAIL = 0xFFC4482C.toInt()
    }
}
