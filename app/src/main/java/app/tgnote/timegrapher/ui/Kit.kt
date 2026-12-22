package app.tgnote.timegrapher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.tx

val SIDE = 18.dp                    // page margin
val CARD: Shape = RoundedCornerShape(20.dp)
val PILL: Shape = RoundedCornerShape(50)

/** The desktop preview replaces this to keep Korean words whole; on Android the text style does that. */
var words: (String) -> String = { it }

@Composable
fun T(s: String, style: TextStyle = Ui.t.body, color: Color = Ui.c.ink, modifier: Modifier = Modifier, align: TextAlign? = null, max: Int = Int.MAX_VALUE) {
    val shown = words(s)   // the screen reader gets the text without the joiners
    Text(shown, if (shown == s) modifier else modifier.semantics { text = AnnotatedString(s) }, color, style = style, textAlign = align, maxLines = max, overflow = TextOverflow.Ellipsis)
}

@Composable
fun T(s: AnnotatedString, style: TextStyle = Ui.t.body, color: Color = Ui.c.ink, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(s, modifier, color, style = style, textAlign = align)

/** A text in a narrow place: gets smaller, down to 70 % of its normal size, before a word is broken or its only line is cut off. */
@Composable
fun Fit(s: String, style: TextStyle = Ui.t.num, color: Color = Ui.c.ink, modifier: Modifier = Modifier, align: TextAlign? = null, max: Int = 1) {
    val shown = words(s)
    BasicText(shown, if (shown == s) modifier else modifier.semantics { text = AnnotatedString(s) }, style.merge(color = color, textAlign = align ?: TextAlign.Unspecified), maxLines = max, overflow = TextOverflow.Ellipsis, autoSize = Shrink(style.fontSize, max == 1))
}
private data class Shrink(val full: TextUnit, val line: Boolean) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val least = 0.7f / maxOf(1f, fontScale); var k = 1f
        while (k > least) { val l = performLayout(constraints, text, full * k); if (!(line && l.hasVisualOverflow) && !broken(l, text.text)) return full * k; k -= 0.05f }
        return full * least
    }
    /** a line ends inside a word; Chinese and Japanese may break anywhere */
    private fun broken(l: TextLayoutResult, s: String) = (0 until l.lineCount - 1).any { i -> val e = l.getLineEnd(i); e in 1 until s.length && tied(s[e - 1]) && tied(s[e]) }
    private fun tied(c: Char) = c in '\uAC00'..'\uD7A3' || c == '\uFEFF' || c == '\u2060' || c.isLetterOrDigit() && c.code < 0x500
}

/** the phone is set to large text: rows need another arrangement */
val bigText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.15f
/** the same size whatever the phone's text size is, for a digit in a small circle */
@Composable
fun TextStyle.fixed(size: Float = fontSize.value): TextStyle = with(LocalDensity.current) { copy(fontSize = size.dp.toSp(), lineHeight = (size * 1.3f).dp.toSp()) }

@Composable
fun Ic(icon: ImageVector, label: String? = null, size: Dp = 22.dp, color: Color = Ui.c.ink, modifier: Modifier = Modifier) = androidx.compose.material3.Icon(icon, label, modifier.size(size), color)

@Composable fun Gap(h: Dp) = Spacer(Modifier.height(h))
@Composable fun GapW(w: Dp) = Spacer(Modifier.width(w))
@Composable fun Line(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Ui.c.line))

// ---- surfaces ----
@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = Ui.c.surface, border: Color = Ui.c.line, pad: PaddingValues = PaddingValues(18.dp), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(CARD).background(color).border(1.dp, border, CARD).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(pad), content = content)

/** heading above a card, with an optional small action at the right */
@Composable
fun Heading(s: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().padding(start = 4.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        T(s, Ui.t.title, modifier = Modifier.weight(1f).semantics { heading() })
        if (action != null) Row(Modifier.heightIn(min = 44.dp).clip(PILL).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { T(action, Ui.t.label, Ui.c.gold); Ic(Icon.Next, size = 15.dp, color = Ui.c.gold) }
    }

// ---- buttons ----
@Composable
private fun press(src: MutableInteractionSource): Float { val p by src.collectIsPressedAsState(); val s by animateFloatAsState(if (p) 0.975f else 1f); return s }

@Composable
fun Primary(s: String, modifier: Modifier = Modifier, icon: ImageVector? = null, on: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(modifier.scale(press(src)).heightIn(min = 54.dp).clip(PILL).background(if (on) Ui.c.fill else Ui.c.line).clickable(src, androidx.compose.foundation.LocalIndication.current, on, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        val c = if (on) Ui.c.onFill else Ui.c.faint
        if (icon != null) { Ic(icon, size = 21.dp, color = c); GapW(9.dp) }
        T(s, Ui.t.button, c, align = TextAlign.Center)
    }
}

@Composable
fun Secondary(s: String, modifier: Modifier = Modifier, icon: ImageVector? = null, on: Boolean = true, color: Color = Ui.c.ink, small: Boolean = false, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(modifier.scale(press(src)).heightIn(min = if (small) 42.dp else 50.dp).clip(PILL).border(1.dp, if (on) Ui.c.brass.copy(alpha = 0.65f) else Ui.c.line, PILL).clickable(src, androidx.compose.foundation.LocalIndication.current, on, role = Role.Button, onClick = onClick).padding(horizontal = if (small) 16.dp else 20.dp, vertical = 9.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        val c = if (on) color else Ui.c.faint
        if (icon != null) { Ic(icon, size = 19.dp, color = if (color == Ui.c.ink && on) Ui.c.gold else c); GapW(8.dp) }
        T(s, if (small) Ui.t.label else Ui.t.bodyB, c, align = TextAlign.Center)
    }
}

@Composable
fun TextBtn(s: String, modifier: Modifier = Modifier, color: Color = Ui.c.gold, icon: ImageVector? = null, onClick: () -> Unit) =
    Row(modifier.heightIn(min = 44.dp).clip(PILL).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Ic(icon, size = 18.dp, color = color); GapW(7.dp) }
        T(s, Ui.t.bodyB, color, align = TextAlign.Center)
    }

@Composable
fun IconBtn(icon: ImageVector, label: String, modifier: Modifier = Modifier, color: Color = Ui.c.ink, size: Dp = 23.dp, onClick: () -> Unit) =
    Box(modifier.size(46.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Ic(icon, label, size, color) }

/** buttons side by side where their texts fit, otherwise one below the other */
@Composable
fun Buttons(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier.fillMaxWidth()) { ms, c ->
    val g = 10.dp.roundToPx(); val n = ms.size; val each = (c.maxWidth - g * (n - 1)) / n; val row = ms.all { it.maxIntrinsicWidth(Constraints.Infinity) <= each }
    val w = if (row) each else c.maxWidth; val h = if (row) ms.maxOf { it.minIntrinsicHeight(w) } else 0; val ps = ms.map { it.measure(Constraints(w, w, h)) }
    layout(c.maxWidth, if (row) ps.maxOf { it.height } else ps.sumOf { it.height } + g * (n - 1)) { var at = 0; for (p in ps) { if (row) p.placeRelative(at, 0) else p.placeRelative(0, at); at += g + if (row) p.width else p.height } }
}

/** small round button with its name below (secondary actions in a row) */
@Composable
fun RowScope.Tool(icon: ImageVector, s: String, on: Boolean = true, onClick: () -> Unit) =
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = on, role = Role.Button, onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp).alpha(if (on) 1f else 0.45f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Ui.c.tint), Alignment.Center) { Ic(icon, size = 21.dp, color = Ui.c.gold) }
        Gap(6.dp); Fit(s, Ui.t.tiny, Ui.c.muted, align = TextAlign.Center, max = 2)
    }

// ---- choices ----
@Composable
fun Chip(s: String, on: Boolean, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Ui.c.ink else Ui.c.surface); val fg by animateColorAsState(if (on) Ui.c.bg else Ui.c.ink)
    Row(modifier.heightIn(min = 40.dp).clip(PILL).background(bg).border(1.dp, if (on) Ui.c.ink else Ui.c.line, PILL).selectable(on, role = Role.RadioButton, onClick = onClick).padding(start = if (lead != null) 6.dp else 15.dp, end = 15.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { lead(); GapW(7.dp) }
        T(s, Ui.t.label, fg, max = 1)
    }
}

/** one of a few, side by side */
@Composable
fun <V> Segments(items: List<Pair<V, String>>, now: V, modifier: Modifier = Modifier, onPick: (V) -> Unit) =
    Row(modifier.fillMaxWidth().clip(PILL).background(Ui.c.tint).padding(3.dp).selectableGroup(), Arrangement.spacedBy(2.dp)) {
        for ((v, s) in items) {
            val on = v == now; val bg by animateColorAsState(if (on) Ui.c.raised else Color.Transparent)
            Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(PILL).background(bg).then(if (on) Modifier.border(1.dp, Ui.c.line, PILL) else Modifier).selectable(on, role = Role.RadioButton) { onPick(v) }.padding(horizontal = 6.dp, vertical = 8.dp), Alignment.Center) { Fit(s, Ui.t.label, if (on) Ui.c.ink else Ui.c.muted, align = TextAlign.Center, max = 2) }
        }
    }

// ---- rows ----
/** a line in a card: icon, title with a second line, something at the right */
@Composable
fun ListRow(title: String, sub: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier, value: String? = null, color: Color = Ui.c.ink, onClick: (() -> Unit)? = null, end: (@Composable () -> Unit)? = null) =
    Row(modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 18.dp, vertical = 13.dp).heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Ic(icon, size = 22.dp, color = if (color == Ui.c.ink) Ui.c.gold else color); GapW(15.dp) }
        val under = value != null && value.length > 7 && bigText
        Column(Modifier.weight(1f)) { T(title, Ui.t.body, color); if (sub != null) T(sub, Ui.t.small, Ui.c.muted); if (under) T(value!!, Ui.t.label, Ui.c.gold) }
        if (value != null && !under) { GapW(10.dp); T(value, Ui.t.label, Ui.c.muted, Modifier.widthIn(max = 170.dp), TextAlign.End) }
        if (end != null) { GapW(12.dp); end() } else if (onClick != null) { GapW(6.dp); Ic(Icon.Next, size = 16.dp, color = Ui.c.faint) }
    }

@Composable
fun SwitchRow(title: String, sub: String? = null, icon: ImageVector? = null, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Ic(icon, size = 22.dp, color = Ui.c.gold); GapW(15.dp) }
        Column(Modifier.weight(1f)) { T(title); if (sub != null) T(sub, Ui.t.small, Ui.c.muted) }
        GapW(14.dp)
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Ui.c.fill, checkedThumbColor = Ui.c.onFill, uncheckedTrackColor = Ui.c.tint, uncheckedThumbColor = Ui.c.faint, uncheckedBorderColor = Ui.c.faint))
    }

/** rows that belong together, divided by fine lines */
@Composable
fun Rows(modifier: Modifier = Modifier, vararg rows: (@Composable () -> Unit)?) = Card(modifier, pad = PaddingValues(0.dp)) {
    rows.filterNotNull().forEachIndexed { i, r -> if (i > 0) Line(Modifier.padding(start = 18.dp)); r() }
}

@Composable
fun Stat(name: String, value: String, modifier: Modifier = Modifier, style: TextStyle = Ui.t.num, align: Alignment.Horizontal = Alignment.CenterHorizontally) =
    Column(modifier.padding(start = if (align == Alignment.Start) 0.dp else 3.dp, end = if (align == Alignment.Start) 8.dp else 3.dp), horizontalAlignment = align) { val a = if (align == Alignment.CenterHorizontally) TextAlign.Center else null; Fit(value, style, align = a); Gap(1.dp); Fit(name, Ui.t.tiny, Ui.c.muted, align = a, max = 2) }

enum class Tone { NOTE, OK, WARN, BAD }
@Composable fun Tone.ink() = when (this) { Tone.NOTE -> Ui.c.gold; Tone.OK -> Ui.c.ok; Tone.WARN -> Ui.c.warn; Tone.BAD -> Ui.c.bad }
@Composable fun Tone.back() = when (this) { Tone.NOTE -> Ui.c.tint; Tone.OK -> Ui.c.okBg; Tone.WARN -> Ui.c.warnBg; Tone.BAD -> Ui.c.badBg }

/** a message with its reason, tinted by how much it matters */
@Composable
fun Banner(tone: Tone, title: String, text: String? = null, modifier: Modifier = Modifier, icon: ImageVector = if (tone == Tone.NOTE) Icon.Info else if (tone == Tone.OK) Icon.Check else Icon.Alert, action: String? = null, onAction: () -> Unit = {}) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(tone.back()).then(if (action != null) Modifier.clickable(role = Role.Button, onClick = onAction) else Modifier).padding(horizontal = 16.dp, vertical = 13.dp)) {
        Ic(icon, size = 20.dp, color = tone.ink(), modifier = Modifier.padding(top = 1.dp)); GapW(12.dp)
        Column(Modifier.weight(1f)) {
            T(title, if (text != null) Ui.t.bodyB else Ui.t.body)
            if (text != null) T(text, Ui.t.small, Ui.c.ink.copy(alpha = 0.82f))
            if (action != null) { Gap(6.dp); T(action, Ui.t.label, tone.ink()) }
        }
    }

@Composable
fun Tag(s: String, tone: Tone, modifier: Modifier = Modifier) = Box(modifier.clip(PILL).background(tone.back()).padding(horizontal = 9.dp, vertical = 3.dp)) { T(s, Ui.t.tiny, tone.ink(), max = 1) }

@Composable
fun Meter(part: Float, modifier: Modifier = Modifier, color: Color = Ui.c.brass, height: Dp = 6.dp) =
    Box(modifier.fillMaxWidth().height(height).clip(PILL).background(Ui.c.line)) { if (part > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0.012f, 1f)).clip(PILL).background(color)) }

// ---- text entry ----
@Composable
fun Field(value: String, label: String, modifier: Modifier = Modifier, hint: String = "", lines: Int = 1, keys: KeyboardOptions = KeyboardOptions.Default, done: KeyboardActions = KeyboardActions.Default, error: String? = null, unit: String? = null, lead: ImageVector? = null, look: VisualTransformation = VisualTransformation.None, onChange: (String) -> Unit) =
    Column(modifier) {
        if (label.isNotEmpty()) T(label, Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 6.dp))
        BasicTextField(value, onChange, Modifier.fillMaxWidth().semantics { if (label.isNotEmpty()) set(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription, listOf(label)) }, textStyle = Ui.t.body.copy(color = Ui.c.ink), singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 8, cursorBrush = SolidColor(Ui.c.fill), keyboardOptions = keys, keyboardActions = done, visualTransformation = look) { inner ->
            Row(Modifier.heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp)).background(Ui.c.raised).border(1.dp, if (error != null) Ui.c.bad else Ui.c.line, RoundedCornerShape(14.dp)).padding(horizontal = 15.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                if (lead != null) { Ic(lead, size = 19.dp, color = Ui.c.faint); GapW(10.dp) }
                Box(Modifier.weight(1f)) { if (value.isEmpty() && hint.isNotEmpty()) Fit(hint, Ui.t.body, Ui.c.faint, max = if (lines == 1) 1 else 4); inner() }
                if (unit != null) { GapW(8.dp); T(unit, Ui.t.label, Ui.c.muted) }
            }
        }
        if (error != null) T(error, Ui.t.small, Ui.c.bad, Modifier.padding(start = 4.dp, top = 5.dp))
    }

/** looks like a text field, opens a chooser */
@Composable
fun PickField(value: String, label: String, modifier: Modifier = Modifier, hint: String = "", icon: ImageVector = Icon.Down, onClick: () -> Unit) = Column(modifier) {
    if (label.isNotEmpty()) T(label, Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 6.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp)).background(Ui.c.raised).border(1.dp, Ui.c.line, RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 15.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Fit(value.ifEmpty { hint }, Ui.t.body, if (value.isEmpty()) Ui.c.faint else Ui.c.ink, Modifier.weight(1f), max = 3); GapW(8.dp); Ic(icon, size = 17.dp, color = Ui.c.gold)
    }
}

// ---- sheets and questions ----
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String?, onClose: () -> Unit, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onClose, sheetState = state, sheetMaxWidth = 560.dp, containerColor = Ui.c.surface, contentColor = Ui.c.ink, scrimColor = Color.Black.copy(alpha = if (Ui.c.dark) 0.6f else 0.4f), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(PILL).background(Ui.c.line)) }) {
        if (title != null) T(title, Ui.t.name, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 4.dp, bottom = 10.dp).semantics { heading() })
        Column((if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(bottom = 22.dp), content = content)
    }
}

/** a choice in a sheet */
@Composable
fun Choice(title: String, on: Boolean, sub: String? = null, lead: (@Composable () -> Unit)? = null, end: String? = null, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onClick).background(if (on) Ui.c.tint.copy(alpha = 0.6f) else Color.Transparent).padding(horizontal = 22.dp, vertical = 11.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { lead(); GapW(14.dp) }
        Column(Modifier.weight(1f)) { T(title, if (on) Ui.t.bodyB else Ui.t.body); if (sub != null) T(sub, Ui.t.small, Ui.c.muted) }
        if (end != null) { GapW(10.dp); T(end, Ui.t.numS, Ui.c.muted) }
        GapW(10.dp); Box(Modifier.size(20.dp)) { if (on) Ic(Icon.Check, size = 20.dp, color = Ui.c.gold) }
    }

@Composable
fun Ask(title: String, text: String?, yes: String, danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) = AlertDialog(onNo,
    confirmButton = { TextBtn(yes, color = if (danger) Ui.c.bad else Ui.c.gold, onClick = onYes) }, dismissButton = { TextBtn(tx("취소"), color = Ui.c.muted, onClick = onNo) },
    title = { T(title, Ui.t.name) }, text = if (text == null) null else { { T(text, Ui.t.body, Ui.c.muted) } }, containerColor = Ui.c.raised, shape = RoundedCornerShape(26.dp), tonalElevation = 0.dp)

// ---- pages ----
@Composable
fun TopBar(title: String, onBack: () -> Unit, close: Boolean = false, end: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(if (close) Icon.Close else Icon.Back, if (close) tx("닫기") else tx("뒤로"), onClick = onBack)
        Fit(title, Ui.t.title, modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() }); end()
    }

/** big title of a tab */
@Composable
fun Title(s: String, sub: String? = null, side: Dp = SIDE, end: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = side + 4.dp, end = maxOf(0.dp, side - 8.dp), top = 14.dp, bottom = 10.dp).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { T(s, Ui.t.screen, modifier = Modifier.semantics { heading() }); if (sub != null) T(sub, Ui.t.small, Ui.c.muted) }; end()
}

@Composable
fun Reveal(on: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(on, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { content() }

/** a light tap in the hand */
@Composable
fun rememberTap(strong: Boolean = false): () -> Unit { val h = LocalHapticFeedback.current; return remember(h, strong) { { h.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove) } } }

/** the lock on a part that belongs to pro */
@Composable
fun ProLock(text: String, onOpen: () -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ui.c.tint).clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(Icon.Lock, size = 19.dp, color = Ui.c.gold); GapW(12.dp); T(text, Ui.t.small, modifier = Modifier.weight(1f)); GapW(10.dp)
        Box(Modifier.clip(PILL).background(Ui.c.fill).padding(horizontal = 12.dp, vertical = 5.dp)) { T(tx("프로"), Ui.t.tiny, Ui.c.onFill) }
    }

/** − value +, steps repeat while held */
@Composable
fun Stepper(value: Double, step: Double, range: ClosedFloatingPointRange<Double>, text: (Double) -> String, modifier: Modifier = Modifier, onChange: (Double) -> Unit) {
    val now by androidx.compose.runtime.rememberUpdatedState(value); val send by androidx.compose.runtime.rememberUpdatedState(onChange)
    @Composable fun Btn(icon: ImageVector, label: String, by: Double) {
        val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState()
        androidx.compose.runtime.LaunchedEffect(down) { if (down) { kotlinx.coroutines.delay(420); while (true) { send((Math.round((now + by) / step) * step).coerceIn(range)); kotlinx.coroutines.delay(70) } } }
        Box(Modifier.size(50.dp).clip(CircleShape).clickable(src, androidx.compose.foundation.LocalIndication.current, onClickLabel = label, role = Role.Button) { send((Math.round((now + by) / step) * step).coerceIn(range)) }, Alignment.Center) { Ic(icon, label, 20.dp, Ui.c.gold) }
    }
    Row(modifier.fillMaxWidth().clip(PILL).background(Ui.c.raised).border(1.dp, Ui.c.line, PILL), verticalAlignment = Alignment.CenterVertically) {
        Btn(Icon.Minus, tx("줄이기"), -step); T(text(value), Ui.t.numS, modifier = Modifier.weight(1f), align = TextAlign.Center); Btn(Icon.Plus, tx("늘리기"), step)
    }
}
