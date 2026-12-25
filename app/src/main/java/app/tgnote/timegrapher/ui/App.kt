package app.tgnote.timegrapher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tgnote.timegrapher.core.tx
import kotlinx.coroutines.delay

private val Tab.icon: ImageVector get() = when (this) { Tab.MEASURE -> Icon.Gauge; Tab.LIBRARY -> Icon.Watch; Tab.WEAR -> Icon.Calendar; Tab.LOG -> Icon.List; Tab.MORE -> Icon.More }
private val Tab.label: String get() = when (this) { Tab.MEASURE -> tx("측정"); Tab.LIBRARY -> tx("보관함"); Tab.WEAR -> tx("착용"); Tab.LOG -> tx("기록"); Tab.MORE -> tx("더보기") }

/** The whole app. [back] installs the phone's back button. */
@Composable
fun App(m: AppModel, back: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> }) = CompositionLocalProvider(LocalApp provides m) {
    back(m.pages.isNotEmpty() || m.tab != Tab.MEASURE) { m.back() }
    val keep = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize().paper()) {
        // two panes need room for the text as large as the phone shows it; the rail saves height on a phone lying on its side
        val wide = maxWidth / maxOf(1f, LocalDensity.current.fontScale) >= 600.dp; val rail = maxWidth >= 840.dp || maxHeight < 480.dp && maxWidth >= 560.dp
        Row(Modifier.fillMaxSize()) {
            if (rail) Rail(m)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(if (rail) WindowInsetsSides.Vertical + WindowInsetsSides.End else WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).then(if (rail) Modifier.fadeBelow(20.dp) else Modifier)) {
                    AnimatedContent(m.tab, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }) { t ->
                        keep.SaveableStateProvider(t) {
                            when (t) { Tab.MEASURE -> MeasureTab(wide); Tab.LIBRARY -> LibraryTab(wide); Tab.WEAR -> WearTab(wide); Tab.LOG -> LogTab(); Tab.MORE -> MoreTab() }
                        }
                    }
                }
                if (!rail) Bar(m)
            }
        }
        val top = m.pages.lastOrNull()
        AnimatedContent(top to m.pages.size, Modifier.fillMaxSize(), transitionSpec = { turn(initialState, targetState) }, contentKey = { it.first }) { (p, _) ->
            if (p != null) Box(Modifier.fillMaxSize().pane(name(p)).paper().windowInsetsPadding(WindowInsets.safeDrawing)) {
                keep.SaveableStateProvider(p.toString()) { Show(p, wide) }
                // while pages change places they take no taps: the second of two quick ones would press something not seen yet, or go back a step too far
                if (p != m.pages.lastOrNull() || transition.currentState != EnterExitState.Visible) Box(Modifier.matchParentSize().pointerInput(Unit) {})
            }
        }
        // a closed page starts from the top next time; one that only lies under another keeps its place
        val seen = remember { mutableSetOf<Page>() }; LaunchedEffect(m.pages.toList()) { seen.filter { it !in m.pages }.forEach { keep.removeState(it.toString()); seen -= it }; seen += m.pages }
        val mv = m.moving; if (mv == AppModel.Moving.RUNS || mv == AppModel.Moving.FAILED) Moving(m, mv)
        val full = tx("저장하지 못했습니다. 휴대폰의 저장 공간을 확인해 주세요."); LaunchedEffect(m.store.failed) { if (m.store.failed) m.say(full) }
        Toast(m, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (rail || top != null) 14.dp else 78.dp))
    }
}

/** the first start after the update: the records of the old version are brought over before anything else is done */
@Composable
private fun Moving(m: AppModel, now: AppModel.Moving) = Box(Modifier.fillMaxSize().pane(tx("워치노트")).paper().windowInsetsPadding(WindowInsets.safeDrawing).padding(30.dp), Alignment.Center) {
    Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Dial("ivory", 120.dp); Gap(24.dp)
        if (now == AppModel.Moving.RUNS) { T(tx("기록을 옮기고 있습니다"), Ui.t.name, align = TextAlign.Center); Gap(8.dp); T(tx("새로 만든 화면으로 시계와 측정 기록을 가져옵니다. 잠시만 기다려 주세요."), Ui.t.body, Ui.c.muted, align = TextAlign.Center) }
        else {
            T(tx("이전 버전의 기록을 아직 옮기지 못했습니다"), Ui.t.name, align = TextAlign.Center); Gap(8.dp)
            T(tx("기록은 지워지지 않고 휴대폰에 그대로 있습니다."), Ui.t.body, Ui.c.muted, align = TextAlign.Center); Gap(22.dp)
            Primary(tx("다시 옮기기"), Modifier.fillMaxWidth()) { m.move() }; Gap(4.dp); TextBtn(tx("나중에 하기"), color = Ui.c.muted) { m.moving = AppModel.Moving.LATER }
        }
    }
}
/** the same, for someone who goes on without the old records for now */
@Composable
fun NotMoved() { val m = LocalApp.current; Banner(Tone.WARN, tx("이전 버전의 기록을 아직 옮기지 못했습니다"), tx("기록은 지워지지 않고 휴대폰에 그대로 있습니다."), action = tx("다시 옮기기")) { m.move() } }

/** pages come in from the side, the measurement and pro from below */
private fun turn(from: Pair<Page?, Int>, to: Pair<Page?, Int>): ContentTransform {
    val on = to.second >= from.second; val p = if (on) to.first else from.first; val t = tween<androidx.compose.ui.unit.IntOffset>(260); val f = tween<Float>(200)
    return if (p == Page.Measuring || p == Page.Pro) (slideInVertically(t) { if (on) it / 5 else 0 } + fadeIn(f)) togetherWith (slideOutVertically(t) { if (on) 0 else it / 5 } + fadeOut(f))
    else (slideInHorizontally(t) { if (on) it / 4 else -it / 8 } + fadeIn(f)) togetherWith (slideOutHorizontally(t) { if (on) -it / 8 else it / 4 } + fadeOut(f))
}

/** covers what lies below, for fingers and for a screen reader, which says the name when it opens */
private fun Modifier.pane(name: String) = semantics { paneTitle = name; isTraversalGroup = true }.pointerInput(Unit) {}
@Composable
private fun name(p: Page): String = when (p) {
    Page.Measuring -> tx("측정"); is Page.OfWatch -> LocalApp.current.store.watch(p.id)?.name ?: ""; is Page.Form -> tx(if (p.id == null) "새 시계" else "시계 편집")
    Page.Pro -> tx("워치노트 프로"); Page.Stats -> tx("같은 시계들과 비교하기"); Page.Month -> tx("월간 리포트"); Page.Help -> tx("잘 재는 법"); Page.About -> tx("앱 정보")
}

@Composable
private fun Show(p: Page, wide: Boolean): Unit? = when (p) {
    Page.Measuring -> MeasuringPage(wide)
    is Page.OfWatch -> LocalApp.current.store.watch(p.id)?.let { WatchPage(it) }
    is Page.Form -> FormPage(p.id)
    Page.Pro -> ProPage(); Page.Stats -> StatsPage(); Page.Month -> MonthlyPage(); Page.Help -> HelpPage(); Page.About -> AboutPage()
}

@Composable
private fun Bar(m: AppModel) = Column(Modifier.fillMaxWidth().background(Ui.c.surface).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
    Line()
    Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 4.dp)) { for (t in Tab.entries) Item(m, t, Modifier.weight(1f)) }
}

@Composable
private fun Rail(m: AppModel) = Row(Modifier.fillMaxHeight().background(Ui.c.surface)) {
    Box(Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)).width(84.dp), Alignment.Center) {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(2.dp)) { for (t in Tab.entries) Item(m, t, Modifier.fillMaxWidth()) }
    }
    Box(Modifier.fillMaxHeight().width(1.dp).background(Ui.c.line))
}

@Composable
private fun Item(m: AppModel, t: Tab, modifier: Modifier) {
    val on = m.tab == t; val bg by animateColorAsState(if (on) Ui.c.tint else Color.Transparent); val fg = if (on) Ui.c.ink else Ui.c.muted
    Column(modifier.selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { m.tab = t }.padding(top = 7.dp, bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp, 30.dp).clip(PILL).background(bg), Alignment.Center) { Ic(t.icon, size = 23.dp, color = if (on) Ui.c.gold else Ui.c.muted) }
        androidx.compose.foundation.layout.Spacer(Modifier.size(2.dp)); Fit(t.label, Ui.t.tiny, fg, Modifier.padding(horizontal = 2.dp), TextAlign.Center)
    }
}

/** short message at the bottom, with an action such as undo */
@Composable
private fun Toast(m: AppModel, modifier: Modifier) {
    val s = m.snack; var last by remember { mutableStateOf(s) }; if (s != null) last = s
    LaunchedEffect(s) { if (s != null) { delay(if (s.action != null) 7000 else 3200); if (m.snack == s) m.snack = null } }
    AnimatedVisibility(s != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        val x = last ?: return@AnimatedVisibility
        Row(Modifier.padding(horizontal = SIDE).widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ui.c.ink).heightIn(min = 50.dp).padding(start = 18.dp, end = if (x.action != null) 6.dp else 18.dp, top = 4.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            T(x.text, Ui.t.small, Ui.c.bg, Modifier.weight(1f).padding(vertical = 8.dp))
            if (x.action != null) TextBtn(x.action, color = if (Ui.c.dark) Color(0xFF76602F) else Color(0xFFCDB580)) { if (m.snack === x) { m.snack = null; x.run() } }
        }
    }
}
