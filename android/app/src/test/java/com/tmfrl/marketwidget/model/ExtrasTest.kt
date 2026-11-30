package com.tmfrl.marketwidget.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    private val fg = FearGreed(62.5, "greed", 58.2, listOf(51.3, 58.2), listOf("2026-11-27", "2026-11-28"))

    @Test fun fearGreedTile() {
        val q = fearGreedQuote(fg)
        assertEquals("FNG", q.id)
        assertEquals("공포·탐욕 탐욕", q.name)
        assertEquals(62.5, q.price!!, 0.0)
        assertEquals(4.3, q.change!!, 0.0)
        assertEquals(7.39, q.change_pct!!, 0.0)
        assertEquals(listOf(51.3, 58.2), q.daily)
        assertEquals("극단적 공포", fearGreedRatingKo("extreme fear"))
    }

    @Test fun visibleQuotes_fearGreedOnlyWhenOn() {
        val builtIn = listOf(Quote("KS11", "코스피", 1.0, 0.0, 0.0))
        assertTrue(visibleQuotes(builtIn, emptyList(), WidgetSettings(), fg).none { it.id == FEAR_GREED_ID })
        assertEquals(FEAR_GREED_ID, visibleQuotes(builtIn, emptyList(), WidgetSettings(show_fear_greed = true), fg).last().id)
        assertTrue(visibleQuotes(builtIn, emptyList(), WidgetSettings(show_fear_greed = true), null).none { it.id == FEAR_GREED_ID })
    }

    @Test fun investorText() {
        assertEquals(
            "외국인 +3,210억 · 기관 −2,700억 · 개인 −500억 (11/28)",
            formatInvestor(InvestorFlow("2026-11-28", 3210.0, -2700.0, -500.0)),
        )
        assertEquals("외국인 −1.2조 · 기관 0억", formatInvestor(InvestorFlow(null, -12000.0, 0.0, null)))
    }

    private fun chart(times: String, closes: String) = """{"chart": {"result": [{"meta": {"regularMarketPrice": 100.0,
        "currentTradingPeriod": {"pre": {"start": 100, "end": 200}, "regular": {"start": 200, "end": 300}, "post": {"start": 300, "end": 400}}},
        "timestamp": $times, "indicators": {"quote": [{"close": $closes}]}}]}}"""

    @Test fun extended_preRegularPost() {
        assertEquals(ExtendedPrice(101.0, 1.0, "pre", 150), parseExtended(chart("[120, 150]", "[100.5, 101.0]")))
        assertNull(parseExtended(chart("[150, 250]", "[100.5, 102.0]")))
        assertEquals(ExtendedPrice(99.0, -1.0, "post", 310), parseExtended(chart("[250, 310, 320]", "[100.0, 99.0, null]")))
        assertNull(parseExtended("""{"chart": {"result": null}}"""))
        assertEquals("프리 101.00 ▲1.00%", formatExtended(ExtendedPrice(101.0, 1.0, "pre", 150)))
    }

    @Test fun holdings_pnlWonAndTileLine() {
        val nvda = CustomTicker("T:NVDA", "NVDA", "엔비디아", KIND_EQUITY, null)
        val samsung = CustomTicker("T:005930.KS", "005930.KS", "삼성전자", KIND_EQUITY, "005930")
        val q = Quote("T:NVDA", "엔비디아", 110.0, 0.0, 0.0, extended = ExtendedPrice(111.0, 0.91, "pre", 1))
        val pnl = holdingPnL(q, Holding("T:NVDA", 10.0, 100.0), "NVDA", 1400.0)!!
        assertEquals(10.0, pnl.pct, 0.0)
        assertEquals(140000.0, pnl.won!!, 0.0)
        assertEquals("+14만원", formatWon(140000.0))
        assertEquals("−1.2억원", formatWon(-123_000_000.0))
        assertEquals("+3,500원", formatWon(3500.0))
        assertNull(holdingPnL(q, Holding("T:NVDA", 10.0, 100.0), "NVDA", null)!!.won)
        val kr = holdingPnL(Quote("T:005930.KS", "삼성전자", 60000.0, 0.0, 0.0), Holding("T:005930.KS", 10.0, 50000.0), "005930.KS", null)!!
        assertEquals(100000.0, kr.won!!, 0.0)

        val settings = setHolding(WidgetSettings(custom = listOf(nvda, samsung), show_extended = true, show_holdings = true), "T:NVDA", 10.0, 100.0)
        assertEquals("프리 111.00 ▲0.91% · 보유 ▲10.00% +14만원", tileExtraLine(q, settings, 1400.0))
        assertNull(tileExtraLine(q, settings.copy(show_extended = false, show_holdings = false), 1400.0))
        assertTrue(setHolding(settings, "T:NVDA", 0.0, 100.0).holdings.isEmpty())
        assertTrue(isUsEquity(nvda))
        assertTrue(!isUsEquity(samsung))
    }

    @Test fun marketData_readsNewFieldsAndOldJson() {
        val text = """{"updated_at": "x", "quotes": [{"id": "KS11", "name": "코스피", "price": 1.0, "change": 0.0, "change_pct": 0.0,
            "investor": {"date": "2026-11-28", "foreign": -1.0, "institution": 2.0, "individual": null}}], "events": [],
            "fear_greed": {"score": 50.0, "rating": "neutral", "previous_close": null, "history": [], "dates": []}}"""
        val data = parseMarketData(text)
        assertEquals(-1.0, data.quotes[0].investor!!.foreign, 0.0)
        assertEquals("neutral", data.fear_greed!!.rating)
        assertNull(parseMarketData("""{"updated_at": "x", "quotes": [], "events": []}""").fear_greed)
    }
}
