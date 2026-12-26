package app.tgnote.timegrapher.ui

import app.tgnote.timegrapher.core.Day
import app.tgnote.timegrapher.core.fix
import app.tgnote.timegrapher.core.intText
import app.tgnote.timegrapher.core.monthsText
import app.tgnote.timegrapher.core.rateText
import app.tgnote.timegrapher.core.short
import app.tgnote.timegrapher.core.tx
import app.tgnote.timegrapher.core.yearMonth
import app.tgnote.timegrapher.data.NO_WATCH
import app.tgnote.timegrapher.data.Pos
import app.tgnote.timegrapher.data.Rec
import app.tgnote.timegrapher.data.Watch
import app.tgnote.timegrapher.logic.Due
import app.tgnote.timegrapher.logic.Health
import app.tgnote.timegrapher.logic.Service
import app.tgnote.timegrapher.logic.Sign
import kotlin.math.roundToInt

// Advice, never a verdict: the app compares a watch with its own usual values and suggests a check-up.

val Health.tone get() = if (strong) Tone.BAD else Tone.WARN
val Health.title get() = tx(if (sign == Sign.RECHECK) "한 번 더 재 보세요" else if (sign == Sign.WIND) "태엽을 감고 다시 재 보세요" else if (strong) "평소와 다릅니다 · 점검 권장" else "평소와 다릅니다")
val Health.text: String get() = when (sign) {
    Sign.RECHECK -> tx("방금 측정이 평소와 다릅니다. 같은 자세로 한 번 더 재 보세요.")
    Sign.WIND -> tx("진폭이 평소 {0}°보다 낮은 {1}°이고 오차도 달라졌습니다. 태엽이 풀리면 이럴 수 있습니다. 충분히 감고 10분 뒤 같은 자세로 다시 재 보세요.", was.roundToInt(), now.roundToInt())
    Sign.FASTER -> tx("평소보다 하루 {0}초 빨라졌습니다. 자석(스피커·노트북·가방 자석) 가까이 둔 적이 있다면 탈자(자기 제거)를 권합니다.", fix(now - was, 1))
    Sign.RATE -> tx("오차가 평소({0}초/일)와 크게 다릅니다({1}초/일). 충격을 받은 적이 있다면 점검을 권합니다.", rateText(was, 1), rateText(now, 1))
    Sign.BEAT -> tx("비트 에러가 평소 {0} ms에서 {1} ms로 커졌습니다. 떨어뜨리거나 부딪힌 적이 있다면 점검을 권합니다.", fix(was, 2), fix(now, 2))
    Sign.AMP -> tx("진폭이 평소 {0}°에서 {1}°로 낮아졌습니다. 태엽을 충분히 감은 뒤 다시 재 보고, 그래도 낮으면 점검을 권합니다.", was.roundToInt(), now.roundToInt())
    Sign.FADING -> tx("최근 진폭이 예전보다 {0}° 낮아졌습니다. 오버홀 시기와 함께 확인해 보세요.", (was - now).roundToInt())
}

val Service.tone get() = when (state) { Due.OK -> Tone.OK; Due.SOON -> Tone.WARN; Due.OVER -> Tone.BAD }
val Service.text: String get() = when (state) {
    Due.OVER -> tx("오버홀 권장 시기({0}년)를 {1} 넘겼습니다", years, monthsText(months))
    Due.SOON -> tx("곧 오버홀 시기 · {0} ({1} 남음)", due.yearMonth, monthsText(months))
    Due.OK -> tx("다음 오버홀 권장 {0} ({1} 남음)", due.yearMonth, monthsText(months))
}

/** "오늘", "어제", "5일 전", then the date */
fun agoText(d: Day, today: Day): String = when (val n = today - d) { 0 -> tx("오늘"); 1 -> tx("어제"); in 2..30 -> tx("{0}일 전", n); else -> if (d.year == today.year) d.short else d.yearMonth }

val Pos.text get() = tx(label)
val Pos.small get() = tx(brief)
fun posText(key: String): String = Pos.of(key)?.small ?: if (key == NO_WATCH) tx("자세 미지정") else key
fun watchText(r: Rec, w: Watch?): String = w?.name ?: if (r.watch == NO_WATCH) tx("시계 미지정") else r.watch
fun bphText(b: Int?): String = if (b == null) tx("bph 자동") else intText(b) + " bph"
fun degText(v: Double): String = (if (v % 1.0 == 0.0) v.roundToInt().toString() else fix(v, 1)) + "°"
fun minutesText(sec: Int): String = if (sec % 60 == 0) tx("{0}분", sec / 60) else tx("{0}초", sec)
