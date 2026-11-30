package com.tmfrl.marketwidget.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * 가격 알림(v1.11). quoteId 지표가 조건을 처음 넘는 순간 안드로이드 알림을 한 번 보낸다.
 * kind: above(값 이상), below(값 이하), drop(등락률 −값% 이하), rise(등락률 +값% 이상). value는 가격 또는 %(양수)다.
 * 가격 조건(above·below)은 그 지표의 큰 차트에 가로 점선으로도 보인다.
 */
@Serializable
data class PriceAlert(
    val id: String = "",
    val quoteId: String = "",
    val kind: String = ALERT_ABOVE,
    val value: Double = 0.0,
    val enabled: Boolean = true,
)

const val ALERT_ABOVE = "above"
const val ALERT_BELOW = "below"
const val ALERT_DROP = "drop"
const val ALERT_RISE = "rise"
val ALERT_KINDS: List<String> = listOf(ALERT_ABOVE, ALERT_BELOW, ALERT_DROP, ALERT_RISE)

/** 알림 최대 개수. */
const val MAX_ALERTS = 20

/** 설정 화면 고르기 글자. */
fun alertKindLabel(kind: String): String = when (kind) {
    ALERT_ABOVE -> "가격 이상"
    ALERT_BELOW -> "가격 이하"
    ALERT_DROP -> "하락률 이상"
    ALERT_RISE -> "상승률 이상"
    else -> kind
}

/** 알림 한 줄 설명. 예: "원/달러 1,450 이상", "S&P500 −1.00% 이하". */
fun alertText(alert: PriceAlert, name: String): String = when (alert.kind) {
    ALERT_ABOVE -> "$name ${formatPrice(alert.value)} 이상"
    ALERT_BELOW -> "$name ${formatPrice(alert.value)} 이하"
    ALERT_DROP -> "$name −${"%.2f".format(abs(alert.value))}% 이하"
    ALERT_RISE -> "$name +${"%.2f".format(abs(alert.value))}% 이상"
    else -> name
}

fun alertId(quoteId: String, kind: String, value: Double): String = "$quoteId|$kind|$value"

/**
 * 화면과 같은 기준의 현재값과 등락률. S&P500·나스닥100의 마감 후에는 타일처럼 선물 환산가와 종가 대비 등락이다(v1.2).
 */
fun alertBasis(quote: Quote): Pair<Double?, Double?> =
    afterCloseChartFor(quote)?.let { it.price to it.change_pct } ?: (quote.price to quote.change_pct)

/** 조건을 만족하는지. 값이 없으면 null(판단하지 않고 이전 상태를 둔다). */
fun alertMet(alert: PriceAlert, quote: Quote): Boolean? {
    val (price, pct) = alertBasis(quote)
    return when (alert.kind) {
        ALERT_ABOVE -> price?.let { it >= alert.value }
        ALERT_BELOW -> price?.let { it <= alert.value }
        ALERT_DROP -> pct?.let { it <= -abs(alert.value) }
        ALERT_RISE -> pct?.let { it >= abs(alert.value) }
        else -> null
    }
}

/**
 * 이번에 보낼 알림과 새 상태. 켜진 알림이 조건을 만족하고 직전 상태가 만족이 아니었을 때(처음 확인 포함)만 보낸다.
 * 조건에서 벗어나면 상태가 false가 되어 다음에 다시 넘을 때 또 보낸다. 판단할 수 없는 알림은 이전 상태를 둔다.
 * 지워진 알림의 상태는 버린다.
 */
fun alertsToFire(alerts: List<PriceAlert>, quotes: Map<String, Quote>, state: Map<String, Boolean>): Pair<List<PriceAlert>, Map<String, Boolean>> {
    val fire = mutableListOf<PriceAlert>()
    val next = mutableMapOf<String, Boolean>()
    alerts.filter { it.enabled }.forEach { alert ->
        val met = quotes[alert.quoteId]?.let { alertMet(alert, it) }
        if (met == null) {
            state[alert.id]?.let { next[alert.id] = it }
            return@forEach
        }
        if (met && state[alert.id] != true) fire += alert
        next[alert.id] = met
    }
    return fire to next
}

/** 큰 차트에 그릴 가격 알림 선(값, 글자). 켜진 가격 조건만이다. */
fun alertLevels(alerts: List<PriceAlert>, quoteId: String): List<Pair<Double, String>> =
    alerts.filter { it.enabled && it.quoteId == quoteId && (it.kind == ALERT_ABOVE || it.kind == ALERT_BELOW) }
        .map { it.value to "알림 ${formatPrice(it.value)}" }

/** 알림 추가. 같은 알림이 있거나 가득 찼거나 값이 0 이하·수가 아니면 그대로다. */
fun addAlert(settings: WidgetSettings, quoteId: String, kind: String, value: Double): WidgetSettings {
    val id = alertId(quoteId, kind, value)
    return when {
        kind !in ALERT_KINDS || value.isNaN() || value.isInfinite() -> settings
        (kind == ALERT_DROP || kind == ALERT_RISE) && value <= 0 -> settings
        settings.alerts.any { it.id == id } || settings.alerts.size >= MAX_ALERTS -> settings
        else -> settings.copy(alerts = settings.alerts + PriceAlert(id, quoteId, kind, value))
    }
}

fun removeAlert(settings: WidgetSettings, id: String): WidgetSettings = settings.copy(alerts = settings.alerts.filterNot { it.id == id })

fun setAlertEnabled(settings: WidgetSettings, id: String, enabled: Boolean): WidgetSettings =
    settings.copy(alerts = settings.alerts.map { if (it.id == id) it.copy(enabled = enabled) else it })

private val stateJson = Json { ignoreUnknownKeys = true }
private val stateSerializer = MapSerializer(String.serializer(), Boolean.serializer())

/** 알림 상태 파일(alert_state.json) 읽기. 깨졌으면 빈 상태다. */
fun parseAlertState(text: String): Map<String, Boolean> = try {
    stateJson.decodeFromString(stateSerializer, text)
} catch (e: IllegalArgumentException) {
    emptyMap()
}

fun encodeAlertState(state: Map<String, Boolean>): String = stateJson.encodeToString(stateSerializer, state)
