package com.tmfrl.marketwidget.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsTest {
    private val krw = Quote("KRW", "원/달러", 1455.0, 5.0, 0.34)
    private val spx = Quote("GSPC", "S&P500", 7400.0, -90.0, -1.2)
    private val above = PriceAlert(alertId("KRW", ALERT_ABOVE, 1450.0), "KRW", ALERT_ABOVE, 1450.0)
    private val drop = PriceAlert(alertId("GSPC", ALERT_DROP, 1.0), "GSPC", ALERT_DROP, 1.0)

    @Test fun met_byKind() {
        assertEquals(true, alertMet(above, krw))
        assertEquals(false, alertMet(above.copy(value = 1460.0), krw))
        assertEquals(true, alertMet(above.copy(kind = ALERT_BELOW, value = 1460.0), krw))
        assertEquals(true, alertMet(drop, spx))
        assertEquals(false, alertMet(drop.copy(value = 1.5), spx))
        assertEquals(false, alertMet(drop.copy(kind = ALERT_RISE), spx))
        assertNull(alertMet(above, krw.copy(price = null)))
    }

    @Test fun fire_onlyOnCrossingAndAgainAfterReset() {
        val quotes = mapOf("KRW" to krw, "GSPC" to spx)
        val (first, s1) = alertsToFire(listOf(above, drop), quotes, emptyMap())
        assertEquals(listOf(above, drop), first)
        // 계속 만족하면 다시 보내지 않는다
        val (second, s2) = alertsToFire(listOf(above, drop), quotes, s1)
        assertTrue(second.isEmpty())
        // 조건에서 벗어났다가 다시 넘으면 또 보낸다
        val (_, s3) = alertsToFire(listOf(above), mapOf("KRW" to krw.copy(price = 1440.0)), s2)
        assertEquals(false, s3[above.id])
        assertEquals(listOf(above), alertsToFire(listOf(above), quotes, s3).first)
    }

    @Test fun fire_skipsDisabledAndKeepsStateWithoutData() {
        val (fire, state) = alertsToFire(listOf(above.copy(enabled = false)), mapOf("KRW" to krw), emptyMap())
        assertTrue(fire.isEmpty() && state.isEmpty())
        val (_, kept) = alertsToFire(listOf(above), emptyMap(), mapOf(above.id to true))
        assertEquals(mapOf(above.id to true), kept)
    }

    @Test fun afterCloseUsesConvertedPriceLikeTile() {
        assertEquals(spx.price to spx.change_pct, alertBasis(spx))
    }

    @Test fun settings_addRemoveToggleAndLevels() {
        val s = addAlert(WidgetSettings(), "KRW", ALERT_ABOVE, 1450.0)
        assertEquals(listOf(above), s.alerts)
        assertEquals(s, addAlert(s, "KRW", ALERT_ABOVE, 1450.0))
        assertEquals(s, addAlert(s, "GSPC", ALERT_DROP, 0.0))
        assertEquals(listOf(1450.0 to "알림 1,450"), alertLevels(s.alerts, "KRW").map { it.first to it.second })
        val off = setAlertEnabled(s, above.id, false)
        assertTrue(alertLevels(off.alerts, "KRW").isEmpty())
        assertTrue(removeAlert(s, above.id).alerts.isEmpty())
        assertEquals("원/달러 1,450 이상", alertText(above, "원/달러"))
        assertEquals("S&P500 −1.00% 이하", alertText(drop, "S&P500"))
    }

    @Test fun state_roundTrip() {
        val state = mapOf("a" to true, "b" to false)
        assertEquals(state, parseAlertState(encodeAlertState(state)))
        assertEquals(emptyMap<String, Boolean>(), parseAlertState("{bad"))
    }
}
