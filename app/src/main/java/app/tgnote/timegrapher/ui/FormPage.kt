package app.tgnote.timegrapher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.Lang
import app.tgnote.timegrapher.core.full
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.data.CatModel
import app.tgnote.timegrapher.data.Catalog
import app.tgnote.timegrapher.data.LA_MAX
import app.tgnote.timegrapher.data.LA_MIN
import app.tgnote.timegrapher.data.LA_USUAL
import app.tgnote.timegrapher.data.Movement
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.data.modelName
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RATES = listOf(14400, 18000, 19800, 21600, 25200, 28800, 36000)

/** A watch as it is being filled in. */
private class Draft(val old: Watch?, id: String) {
    private val start = old ?: Watch(id, "")
    var w by mutableStateOf(start)
    var la by mutableStateOf(laText(start.la)); var price by mutableStateOf(if (start.price > 0) start.price.toString() else "")
    /** the name was filled in from the model and may follow it */
    var auto = old == null
    val laOk get() = la.replace(',', '.').toDoubleOrNull()?.let { it in LA_MIN..LA_MAX } == true
    fun done() = w.copy(name = w.name.trim().replace(Regex("\\s+"), " "), la = la.replace(',', '.').toDoubleOrNull() ?: LA_USUAL, price = price.toLongOrNull() ?: 0, memo = w.memo.trim())
    val changed get() = done() != start || !laOk

    fun pick(m: CatModel?) {
        if (m == null) { w = w.copy(brand = "", model = "", modelText = ""); return }
        val one = m.movs.singleOrNull(); w = w.copy(brand = m.brand, model = m.id, modelText = "")
        if (one != null) pick(one) else if (m.movs.isNotEmpty() && m.movs.none { it.value == w.mov }) {
            // until one is chosen: what they have in common; values that came with the old movement go with it
            val had = w.mov.isNotEmpty(); w = w.copy(mov = "", bph = m.bph ?: if (had) null else w.bph); (m.la ?: if (had) LA_USUAL else null)?.let { la = laText(it) }
        }
        name(m.full)
    }
    fun type(s: String) { val t = s.trim().replace(Regex("\\s+"), " ").take(60); w = w.copy(brand = "", model = Catalog.customKey(t), modelText = t); name(t) }
    fun pick(v: Movement?) { w = if (v == null) w.copy(mov = "") else { la = laText(v.la ?: LA_USUAL); w.copy(mov = v.value, bph = v.bph) } }
    private fun name(full: String) { if (auto || w.name.isBlank()) { auto = true; w = w.copy(name = short(full)) } }
    /** at most 40 letters: first without the part in brackets, then cut between words */
    private fun short(s: String): String { if (s.length <= 40) return s; val a = s.replace(Regex("\\s*\\([^)]*\\)\\s*$"), ""); return if (a.length <= 40) a else a.take(41).substringBeforeLast(' ') }
}
private fun laText(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormPage(id: String?) {
    val m = LocalApp.current; val d = remember { Draft(m.store.watch(id), id ?: "w${m.clock()}") }; val w = d.w
    var sheet by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }; var crop by remember { mutableStateOf<ImageBitmap?>(null) }; val scroll = rememberScrollState(); val scope = rememberCoroutineScope()
    DisposableEffect(d) { m.guard = { if (crop != null) { crop = null; true } else if (d.changed && sheet != "leave") { sheet = "leave"; true } else false }; onDispose { m.guard = null } }
    fun close() { m.pages.removeAll { it is Page.Form } }
    fun save() {
        tried = true; val n = d.done(); if (n.name.isEmpty()) { scope.launch { scroll.animateScrollTo(0) }; return }; if (!d.laOk) return
        m.save(n); close(); m.say(tx("'{0}'을(를) 저장했습니다.", n.name))
    }
    crop?.let { i -> CropPhoto(i, { crop = null }) { p -> crop = null; d.w = d.w.copy(photo = p) }; return }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(tx(if (d.old == null) "새 시계" else "시계 편집"), { m.back() }, close = true) { TextBtn(tx("저장")) { save() } }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).padding(horizontal = SIDE).padding(top = 6.dp, bottom = 30.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val pic = tx("시계 사진"); Box(Modifier.clip(CircleShape).semantics { contentDescription = pic }.clickable(role = Role.Button, onClickLabel = tx(if (w.photo.isEmpty()) "사진 넣기" else "사진 바꾸기")) { sheet = "photo" }) { PhotoOrDial(w.photo, w.dial, 132.dp, crown = false) }
                    TextBtn(tx(if (w.photo.isEmpty()) "사진 넣기" else "사진 바꾸기"), icon = Icon.Camera) { sheet = "photo" }
                    if (w.photo.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (x in DIALS) { val on = x.key == w.dial; Box(Modifier.size(42.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { d.w = d.w.copy(dial = x.key) }.semantics { contentDescription = x.name }, Alignment.Center) { if (on) Box(Modifier.size(38.dp).border(2.dp, Ui.c.fill, CircleShape)); Box(Modifier.size(28.dp).clip(CircleShape).background(Brush.linearGradient(listOf(x.hi, x.lo))).border(1.dp, Ui.c.brassEdge.copy(alpha = 0.6f), CircleShape)) } }
                    }
                }
                Gap(18.dp)
                PickField(w.modelName, tx("모델"), hint = tx("브랜드나 모델로 찾기"), icon = Icon.Search) { sheet = "model" }
                val cat = Catalog.model(w.model)
                if (cat != null && cat.movs.size > 1) { Gap(10.dp); T(tx("이 모델은 무브먼트가 여러 가지입니다. 맞는 것을 눌러 주세요."), Ui.t.small, if (w.mov.isEmpty()) Ui.c.warn else Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 8.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { for (v in cat.movs) Chip(v.name, v.value == w.mov) { d.pick(v) } } }
                Gap(14.dp)
                Field(w.name, tx("이름"), hint = tx("예: 다이버 블랙, 아버지 선물 시계"), keys = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), error = if (tried && w.name.isBlank()) tx("시계 이름을 입력해 주세요.") else null) { s -> d.auto = false; d.w = w.copy(name = s.take(40)) }
                Gap(22.dp); Heading(tx("측정에 쓰는 값"))
                Card(pad = PaddingValues(16.dp)) {
                    if (cat == null || cat.movs.size == 1) { PickField(Catalog.movement(w.mov)?.name ?: "", tx("무브먼트"), hint = tx("모름")) { sheet = "mov" }; Gap(14.dp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PickField(w.bph?.let(::intText) ?: tx("자동"), tx("진동수 (bph)"), Modifier.weight(1f)) { sheet = "bph" }
                        Field(d.la, tx("리프트 앵글"), Modifier.weight(1f), keys = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), unit = "°", error = if (!d.laOk) tx("30~65 사이로 넣어 주세요.") else null) { s -> d.la = s.filter { it.isDigit() || it == '.' || it == ',' }.take(5) }
                    }
                    Gap(10.dp); T(tx("모르면 그대로 두세요. 진동수는 소리로 찾고, 리프트 앵글은 진폭 계산에만 쓰입니다(보통 52°)."), Ui.t.small, Ui.c.muted)
                }
                Gap(14.dp); Heading(tx("구매와 오버홀"))
                Card(pad = PaddingValues(16.dp)) {
                    PickField(w.bought?.full ?: "", tx("구매일 (내가 산 날)"), hint = tx("선택"), icon = Icon.Calendar) { sheet = "bought" }; Gap(14.dp)
                    PickField(w.stamp?.full ?: "", tx("스탬핑 날짜 (보증서에 찍힌 날)"), hint = tx("선택"), icon = Icon.Calendar) { sheet = "stamp" }; Gap(14.dp)
                    PickField(w.service?.full ?: "", tx("최근 오버홀 일자"), hint = tx("선택"), icon = Icon.Calendar) { sheet = "service" }; Gap(14.dp)
                    T(tx("오버홀 권장 주기"), Ui.t.label, Ui.c.muted, Modifier.padding(start = 4.dp, bottom = 6.dp)); Stepper(w.svcYears.toDouble(), 1.0, 3.0..max(10.0, w.svcYears.toDouble()), { tx("{0}년", it.toInt()) }) { v -> d.w = d.w.copy(svcYears = v.toInt()) }
                    T(tx("보통 4~7년마다 권장됩니다. 최근 오버홀, 스탬핑, 구매일 순으로 있는 날짜부터 셉니다."), Ui.t.small, Ui.c.muted, Modifier.padding(start = 4.dp, top = 8.dp)); Gap(14.dp)
                    Field(d.price, tx("구매가"), hint = tx("선택"), keys = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), look = Grouped) { s -> d.price = s.filter { it in '0'..'9' }.trimStart('0').take(12) }
                }
                Gap(18.dp); Field(w.memo, tx("메모"), hint = tx("스트랩, 특이사항, 산 곳"), lines = 3, keys = KeyboardOptions(KeyboardCapitalization.Sentences)) { s -> d.w = w.copy(memo = s.take(1000)) }
                Gap(22.dp); Primary(tx("저장"), Modifier.fillMaxWidth()) { save() }
                if (d.old != null) { Gap(6.dp); TextBtn(tx("이 시계 지우기"), Modifier.align(Alignment.CenterHorizontally), Ui.c.bad, Icon.Trash) { sheet = "delete" } }
            }
        }
    }
    val shut = { sheet = "" }
    when (sheet) {
        "leave" -> Ask(tx("저장하지 않고 닫을까요?"), tx("바꾼 내용이 사라집니다."), tx("닫기"), true, shut) { close() }
        "delete" -> Ask(tx("'{0}'을(를) 지울까요?", d.old!!.name), tx("측정 기록은 남습니다. 지운 직후에는 되돌릴 수 있습니다."), tx("지우기"), true, shut) { shut(); m.remove(d.old) }
        "photo" -> Sheet(tx("시계 사진"), shut) {
            val got: (ImageBitmap?) -> Unit = { i -> if (i == null) m.say(tx("사진을 불러오지 못했습니다.")) else crop = i }
            ListRow(tx("사진 찍기"), icon = Icon.Camera, onClick = { shut(); m.host.pickPhoto(true, got) }); ListRow(tx("사진 고르기"), icon = Icon.Image, onClick = { shut(); m.host.pickPhoto(false, got) })
            if (w.photo.isNotEmpty()) ListRow(tx("사진 지우기"), icon = Icon.Trash, color = Ui.c.bad, onClick = { shut(); d.w = w.copy(photo = "") }, end = {})
        }
        "model" -> ModelSheet(w, shut, { d.pick(it); shut() }) { d.type(it); shut() }
        "mov" -> MovementSheet(w, shut) { d.pick(it); shut() }
        "bph" -> Sheet(tx("진동수 (bph)"), shut) { Choice(tx("자동"), w.bph == null, tx("소리로 찾습니다")) { d.w = w.copy(bph = null); shut() }; for (b in RATES) Choice(intText(b), w.bph == b, tx("1초에 {0}번", laText(b / 3600.0))) { d.w = w.copy(bph = b); shut() } }
        "bought" -> DateSheet(tx("구매일 (내가 산 날)"), w.bought, m.today, shut) { d.w = w.copy(bought = it); shut() }
        "stamp" -> DateSheet(tx("스탬핑 날짜 (보증서에 찍힌 날)"), w.stamp ?: w.bought, m.today, shut, w.stamp != null) { d.w = w.copy(stamp = it); shut() }
        "service" -> DateSheet(tx("최근 오버홀 일자"), w.service, m.today, shut) { d.w = w.copy(service = it); shut() }
    }
}
private fun cat(w: Watch) = Catalog.model(w.model)?.movs?.takeIf { it.isNotEmpty() }

/** 5400000 → 5,400,000 while typing */
private object Grouped : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text; val sep = java.text.DecimalFormatSymbols.getInstance(Lang.locale).groupingSeparator; val out = StringBuilder(); val map = IntArray(raw.length + 1)
        for (i in raw.indices) { if (i > 0 && (raw.length - i) % 3 == 0) out.append(sep); map[i] = out.length; out.append(raw[i]) }
        map[raw.length] = out.length
        return TransformedText(AnnotatedString(out.toString()), object : OffsetMapping { override fun originalToTransformed(offset: Int) = map[offset.coerceIn(0, raw.length)]; override fun transformedToOriginal(offset: Int) = map.indexOfFirst { it >= offset }.let { if (it < 0) raw.length else it } })
    }
}

// ---- model ----
@Composable
private fun ModelSheet(w: Watch, onClose: () -> Unit, onPick: (CatModel?) -> Unit, onType: (String) -> Unit) {
    var q by remember { mutableStateOf("") }; val l = remember(q) { Catalog.find(q) }
    Sheet(tx("모델"), onClose, scroll = false) {
        Field(q, "", Modifier.padding(horizontal = 18.dp), hint = tx("예: 튜더 블랙베이, Hamilton"), keys = KeyboardOptions(imeAction = ImeAction.Search), lead = Icon.Search) { q = it.take(60) }; Gap(8.dp)
        LazyColumn(Modifier.weight(1f, false).fillMaxWidth()) {
            val t = q.trim()
            if (t.length >= 2) item { ListRow(tx("'{0}' 직접 입력", t), if (Catalog.labelOk(t)) tx("목록에 없는 모델이면 이 이름으로 등록합니다.") else tx("등록할 수 있지만 익명 통계에서는 모델 이름을 뺍니다."), Icon.Edit, onClick = { onType(t) }) }
            else if (w.model.isNotEmpty()) item { ListRow(tx("모델 지우기"), icon = Icon.Close, onClick = { onPick(null) }, end = {}) }
            for ((brand, ms) in l.groupBy { it.brand }) {
                item(key = brand) { T(brand, Ui.t.label, Ui.c.gold, Modifier.padding(start = 22.dp, top = 14.dp, bottom = 4.dp)) }
                items(ms, key = { it.id }) { x -> Choice(x.name, x.id == w.model, x.movs.joinToString(", ") { it.name }.ifEmpty { null }) { onPick(x) } }
            }
            if (l.isEmpty() && t.length < 2) item { T(tx("찾는 모델이 없습니다."), Ui.t.small, Ui.c.muted, Modifier.padding(22.dp)) }
            item { Gap(20.dp) }
        }
    }
}

@Composable
private fun MovementSheet(w: Watch, onClose: () -> Unit, onPick: (Movement?) -> Unit) = Sheet(tx("무브먼트"), onClose, scroll = false) {
    var q by remember { mutableStateOf("") }; val own = cat(w); val all = own ?: remember { Catalog.movements.sortedBy { it.name.lowercase() } }; val l = all.filter { it.fits(q) }
    if (own == null) { Field(q, "", Modifier.padding(horizontal = 18.dp), hint = tx("예: 2824, 미요타"), keys = KeyboardOptions(imeAction = ImeAction.Search), lead = Icon.Search) { q = it.take(40) }; Gap(8.dp) }
    LazyColumn(Modifier.weight(1f, false).fillMaxWidth()) {
        if (q.isBlank() || l.isEmpty()) item { Choice(tx("모름"), w.mov.isEmpty(), if (l.isEmpty()) tx("목록에 없으면 '모름'으로 두고 진동수만 넣어도 됩니다.") else null) { onPick(null) } }
        items(l, key = { it.value }) { v -> Choice(v.name, v.value == w.mov, bphText(v.bph) + (v.la?.let { " · " + degText(it) } ?: "")) { onPick(v) } }
    }
}

// ---- dates ----
/** year, month and day on three wheels: quick for dates many years ago */
@Composable
private fun DateSheet(title: String, value: Day?, today: Day, onClose: () -> Unit, clear: Boolean = value != null, onPick: (Day?) -> Unit) {
    val s = value ?: today; var y by remember { mutableIntStateOf(s.year) }; var mo by remember { mutableIntStateOf(s.month) }; var d by remember { mutableIntStateOf(s.day) }
    val first = min(1930, s.year); val n = Day.daysIn(y, mo); val day = Day.of(y, mo, min(d, n)); val code = Lang.code
    Sheet(title, onClose, scroll = false) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp), Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(WHEEL).clip(RoundedCornerShape(12.dp)).background(Ui.c.tint))
            val years: @Composable (Modifier) -> Unit = { x -> Wheel((first..today.year).map { "$it" + if (code == "ko" || code == "ja" || code == "zh") tx("년") else "" }, y - first, x) { y = first + it } }
            val months: @Composable (Modifier) -> Unit = { x -> Wheel(remember(code) { java.text.DateFormatSymbols.getInstance(Lang.locale).shortMonths.take(12) }, mo - 1, x) { mo = it + 1 } }
            val days: @Composable (Modifier) -> Unit = { x -> Wheel((1..n).map { "$it" + if (code == "ko" || code == "ja" || code == "zh") tx("일") else "" }, min(d, n) - 1, x) { d = it + 1 } }
            Row(Modifier.fillMaxWidth()) { for (f in when (code) { "en" -> listOf(months, days, years); "de" -> listOf(days, months, years); else -> listOf(years, months, days) }) f(Modifier.weight(1f)) }
        }
        val late = day > today; T(if (late) tx("오늘 이후 날짜는 고를 수 없습니다.") else day.full, Ui.t.small, if (late) Ui.c.bad else Ui.c.muted, Modifier.fillMaxWidth().padding(vertical = 10.dp), TextAlign.Center)
        Column(Modifier.padding(horizontal = 22.dp)) { Primary(tx("확인"), Modifier.fillMaxWidth(), on = !late) { onPick(day) }; if (clear) TextBtn(tx("날짜 지우기"), Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), Ui.c.bad) { onPick(null) } }
    }
}
private val WHEEL = 42.dp
@Composable
private fun Wheel(items: List<String>, at: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    val st = rememberLazyListState(at); val px = with(LocalDensity.current) { WHEEL.toPx() }; val tap = rememberTap(); val send by rememberUpdatedState(onPick); val scope = rememberCoroutineScope()
    val mid by remember(items.size) { derivedStateOf { (st.firstVisibleItemIndex + if (st.firstVisibleItemScrollOffset > px / 2) 1 else 0).coerceIn(0, items.lastIndex) } }
    var was by remember { mutableIntStateOf(at) }
    LaunchedEffect(mid) { if (mid != was) { was = mid; tap(); send(mid) } }
    LazyColumn(modifier.height(WHEEL * 5), st, PaddingValues(vertical = WHEEL * 2), flingBehavior = rememberSnapFlingBehavior(st)) {
        itemsIndexed(items) { i, s -> val far = kotlin.math.abs(i - mid); Box(Modifier.fillMaxWidth().height(WHEEL).clickable { scope.launch { st.animateScrollToItem(i) } }.alpha(if (far == 0) 1f else if (far == 1) 0.5f else 0.22f), Alignment.Center) { T(s, if (far == 0) Ui.t.num else Ui.t.numS, max = 1, align = TextAlign.Center) } }
    }
}

// ---- photo ----
/** move and zoom the photo behind the round window; the square around it is kept (640 px) */
@OptIn(ExperimentalEncodingApi::class)
@Composable
private fun CropPhoto(img: ImageBitmap, onClose: () -> Unit, onDone: (String) -> Unit) {
    val m = LocalApp.current; val scope = rememberCoroutineScope(); var zoom by remember { mutableStateOf(1f) }; var off by remember { mutableStateOf(Offset.Zero) }; var side by remember { mutableStateOf(1f) }; var busy by remember { mutableStateOf(false) }
    val iw = img.width.toFloat(); val ih = img.height.toFloat(); fun base() = side / min(iw, ih)
    fun limit(o: Offset, z: Float): Offset { val k = base() * z; val x = max(0f, (iw * k - side) / 2); val y = max(0f, (ih * k - side) / 2); return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y)) }
    Column(Modifier.fillMaxSize().background(Color(0xFF151310))) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn(Icon.Close, tx("닫기"), color = Color(0xFFEFE6D3), onClick = onClose); T(tx("사진 맞추기"), Ui.t.title, Color(0xFFEFE6D3)) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds(), Alignment.Center) {
            val px = with(LocalDensity.current) { (min(maxWidth.toPx(), maxHeight.toPx()) - 36.dp.toPx()) }; if (side != px) side = px
            Canvas(Modifier.fillMaxSize().pointerInput(img) { detectTransformGestures { c, pan, z, _ -> val to = (zoom * z).coerceIn(1f, 6f); val o = c - Offset(size.width / 2f, size.height / 2f); off = limit((off - o) * (to / zoom) + o + pan, to); zoom = to } }) {
                val k = base() * zoom; val w = iw * k; val h = ih * k; val c = Offset(size.width / 2, size.height / 2); val o = limit(off, zoom)
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((c.x + o.x - w / 2).roundToInt(), (c.y + o.y - h / 2).roundToInt()), IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.Medium)
                drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(c, side / 2)) }, Color(0xCC151310)); drawCircle(Color(0xFFB39A66), side / 2, c, style = Stroke(2.dp.toPx()))
            }
        }
        T(tx("두 손가락으로 키우고, 끌어서 시계를 원 안에 맞추세요."), Ui.t.small, Color(0xFFABA08B), Modifier.fillMaxWidth().padding(16.dp), TextAlign.Center)
        Primary(tx("이 사진 쓰기"), Modifier.fillMaxWidth().padding(horizontal = SIDE).padding(bottom = 16.dp), on = !busy) {
            busy = true; val k = base() * zoom; val o = limit(off, zoom); val s = (side / k).roundToInt().coerceIn(1, min(img.width, img.height)); val x = (iw / 2 - o.x / k - s / 2f).roundToInt().coerceIn(0, img.width - s); val y = (ih / 2 - o.y / k - s / 2f).roundToInt().coerceIn(0, img.height - s)
            scope.launch {
                val url = withContext(Dispatchers.Default) { val n = min(640, s); val out = ImageBitmap(n, n); androidx.compose.ui.graphics.Canvas(out).drawImageRect(img, IntOffset(x, y), IntSize(s, s), IntOffset.Zero, IntSize(n, n), Paint().apply { filterQuality = FilterQuality.High }); "data:image/jpeg;base64," + Base64.encode(m.host.encode(out, false)) }
                onDone(url)
            }
        }
    }
}
