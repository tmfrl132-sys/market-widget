@file:Suppress("PropertyName")

package com.tmfrl.marketwidget.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/*
 * v1.12 켜고 끄는 추가 정보. 모두 설정에서 켜야 보인다.
 * - 공포·탐욕 지수(CNN, 수집기): 타일 하나
 * - 코스피·코스닥 투자자별 순매수(네이버, 수집기): 큰 차트 위 한 줄
 * - 미국 개별주 프리·애프터마켓(Yahoo, 기기): 추가 종목 타일 아래 한 줄
 * - 보유 종목 손익(설정에 입력): 추가 종목 타일 아래 한 줄
 */

/** CNN 공포·탐욕 지수. history·dates는 1:1인 일별 점수(뉴욕 날짜)다. */
@Serializable
data class FearGreed(
    val score: Double = 0.0,
    val rating: String = "",
    val previous_close: Double? = null,
    val history: List<Double> = emptyList(),
    val dates: List<String> = emptyList(),
)

/** 투자자별 순매수(억원). date는 그 거래일(YYYY-MM-DD), 개인은 없을 수 있다. */
@Serializable
data class InvestorFlow(val date: String? = null, val foreign: Double = 0.0, val institution: Double = 0.0, val individual: Double? = null)

/** 프리·애프터마켓 가격. session은 "pre" 또는 "post", change_pct는 정규장 가격(meta.regularMarketPrice) 대비 %, time은 봉 시각(초). */
@Serializable
data class ExtendedPrice(val price: Double = 0.0, val change_pct: Double = 0.0, val session: String = "pre", val time: Long = 0)

/** 보유 수량과 평균 단가(종목 통화). id는 추가 종목 id("T:...")다. */
@Serializable
data class Holding(val id: String = "", val quantity: Double = 0.0, val average: Double = 0.0)

const val FEAR_GREED_ID = "FNG"

fun fearGreedRatingKo(rating: String): String = when (rating.lowercase(Locale.US)) {
    "extreme fear" -> "극단적 공포"
    "fear" -> "공포"
    "neutral" -> "중립"
    "greed" -> "탐욕"
    "extreme greed" -> "극단적 탐욕"
    else -> rating
}

private fun round2(value: Double) = round(value * 100) / 100

/** 공포·탐욕 타일. 값은 점수(0~100), 등락은 전일 점수 대비, 1개월~1년 차트는 일별 점수다. */
fun fearGreedQuote(fg: FearGreed): Quote {
    val prev = fg.previous_close
    val history = if (fg.history.size == fg.dates.size) fg.history else emptyList()
    return Quote(
        id = FEAR_GREED_ID,
        name = "공포·탐욕 ${fearGreedRatingKo(fg.rating)}".trim(),
        price = fg.score,
        change = prev?.let { round2(fg.score - it) },
        change_pct = prev?.takeIf { it > 0 }?.let { round2((fg.score - it) / it * 100) },
        daily = history,
        daily_dates = if (history.isEmpty()) emptyList() else fg.dates,
        chart = history.takeLast(63),
    )
}

private val eokFormat = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))

private fun signedEok(value: Double): String {
    val sign = if (value > 0) "+" else if (value < 0) "−" else ""
    return if (abs(value) >= 10000) "$sign${"%.1f".format(Locale.US, abs(value) / 10000)}조" else "$sign${eokFormat.format(abs(value))}억"
}

/** "외국인 +3,210억 · 기관 −2,700억 · 개인 −500억 (11/28)". */
fun formatInvestor(flow: InvestorFlow): String {
    val parts = listOfNotNull(
        "외국인 ${signedEok(flow.foreign)}",
        "기관 ${signedEok(flow.institution)}",
        flow.individual?.let { "개인 ${signedEok(it)}" },
    )
    val day = flow.date?.takeIf { it.length == 10 }?.let { "${it.substring(5, 7).toInt()}/${it.substring(8, 10).toInt()}" }
    return parts.joinToString(" · ") + (day?.let { " ($it)" }.orEmpty())
}

private val json = Json { ignoreUnknownKeys = true }

private fun JsonElement?.field(name: String): JsonElement? = (this as? JsonObject)?.get(name)
private fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.longOrNull
private fun JsonElement?.double(): Double? = (this as? JsonPrimitive)?.doubleOrNull

/**
 * Yahoo range=1d&interval=5m&includePrePost=true 응답에서 프리·애프터마켓 마지막 가격을 읽는다.
 * 마지막 봉이 정규장 시작 전이면 프리, 정규장 끝 이후면 애프터이고, 정규장 안이면 null이다(정규장 시세가 이미 있다).
 * 기준은 meta.regularMarketPrice(프리에는 전일 종가, 애프터에는 그날 종가)다. 형식이 다르면 null.
 */
fun parseExtended(text: String): ExtendedPrice? {
    val result = (json.parseToJsonElement(text).field("chart").field("result") as? JsonArray)?.firstOrNull() ?: return null
    val meta = result.field("meta")
    val regular = meta.field("currentTradingPeriod").field("regular")
    val start = regular.field("start").long() ?: return null
    val end = regular.field("end").long() ?: return null
    val base = meta.field("regularMarketPrice").double()?.takeIf { it > 0 } ?: return null
    val times = (result.field("timestamp") as? JsonArray)?.map { it.long() } ?: return null
    val quote = (result.field("indicators").field("quote") as? JsonArray)?.firstOrNull()
    val closes = (quote.field("close") as? JsonArray)?.map { it.double() } ?: return null
    if (times.size != closes.size) return null
    val last = times.indices.lastOrNull { times[it] != null && closes[it] != null } ?: return null
    val time = times[last]!!
    val price = closes[last]!!
    val session = when {
        time < start -> "pre"
        time >= end -> "post"
        else -> return null
    }
    return ExtendedPrice(round2(price), round2((price / base - 1) * 100), session, time)
}

/** "프리 123.45 ▲0.52%", "애프터 …". */
fun formatExtended(ext: ExtendedPrice): String =
    (if (ext.session == "pre") "프리 " else "애프터 ") + formatPrice(ext.price) + " " + formatChangeBadge(ext.change_pct)

/** 보유 손익. pct는 평균 단가 대비 %, won은 원화 손익(미국 주식은 원/달러로 환산, 환율이 없으면 null)이다. */
data class HoldingPnL(val pct: Double, val won: Double?)

fun holdingPnL(quote: Quote, holding: Holding, symbol: String, krwRate: Double?): HoldingPnL? {
    val price = quote.price ?: return null
    if (holding.quantity <= 0 || holding.average <= 0) return null
    val local = (price - holding.average) * holding.quantity
    val won = if (isKoreanSymbol(symbol)) local else krwRate?.let { local * it }
    return HoldingPnL(round2((price / holding.average - 1) * 100), won)
}

/** "+48만원", "−1.2억원", "+3,500원". */
fun formatWon(amount: Double): String {
    val sign = if (amount > 0) "+" else if (amount < 0) "−" else ""
    val a = abs(amount)
    return sign + when {
        a >= 1e8 -> "%.1f억원".format(Locale.US, a / 1e8)
        a >= 1e4 -> "${eokFormat.format(round(a / 1e4))}만원"
        else -> "${eokFormat.format(round(a))}원"
    }
}

/** "보유 ▲12.30% +48만원". */
fun formatHolding(pnl: HoldingPnL): String = "보유 ${formatChangeBadge(pnl.pct)}" + (pnl.won?.let { " ${formatWon(it)}" }.orEmpty())

/**
 * 추가 종목 타일 아래 한 줄(켠 것만). 프리·애프터와 보유 손익을 " · "로 잇는다. 보일 것이 없으면 null.
 */
fun tileExtraLine(quote: Quote, settings: WidgetSettings, krwRate: Double?): String? {
    val parts = mutableListOf<String>()
    if (settings.show_extended) quote.extended?.let { parts += formatExtended(it) }
    if (settings.show_holdings) {
        val ticker = settings.custom.firstOrNull { it.id == quote.id }
        val holding = settings.holdings.firstOrNull { it.id == quote.id }
        if (ticker != null && holding != null) holdingPnL(quote, holding, ticker.symbol, krwRate)?.let { parts += formatHolding(it) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** 보유 입력. 수량이나 평균 단가가 0 이하면 지운다. */
fun setHolding(settings: WidgetSettings, id: String, quantity: Double, average: Double): WidgetSettings {
    val rest = settings.holdings.filterNot { it.id == id }
    return settings.copy(holdings = if (quantity > 0 && average > 0) rest + Holding(id, quantity, average) else rest)
}

/** 미국 개별주인지(프리·애프터마켓 대상). */
fun isUsEquity(ticker: CustomTicker): Boolean =
    ticker.kind == KIND_EQUITY && !isKoreanSymbol(ticker.symbol) && !ticker.symbol.contains('.')
