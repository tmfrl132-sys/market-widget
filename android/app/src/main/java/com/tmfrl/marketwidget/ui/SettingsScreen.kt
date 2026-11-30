package com.tmfrl.marketwidget.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.tmfrl.marketwidget.data.CustomRepository
import com.tmfrl.marketwidget.data.EarningsRepository
import com.tmfrl.marketwidget.model.DEFAULT_EARNINGS
import com.tmfrl.marketwidget.model.COMPOSITE_OPS
import com.tmfrl.marketwidget.model.Composite
import com.tmfrl.marketwidget.model.DEFAULT_COMPOSITES
import com.tmfrl.marketwidget.model.MAX_COMPOSITES
import com.tmfrl.marketwidget.model.addComposite
import com.tmfrl.marketwidget.model.compositesOf
import com.tmfrl.marketwidget.model.makeComposite
import com.tmfrl.marketwidget.model.opSymbol
import com.tmfrl.marketwidget.model.removeComposite
import com.tmfrl.marketwidget.model.ALERT_ABOVE
import com.tmfrl.marketwidget.model.ALERT_KINDS
import com.tmfrl.marketwidget.model.MAX_ALERTS
import com.tmfrl.marketwidget.model.addAlert
import com.tmfrl.marketwidget.model.alertKindLabel
import com.tmfrl.marketwidget.model.alertText
import com.tmfrl.marketwidget.model.removeAlert
import com.tmfrl.marketwidget.model.setAlertEnabled
import com.tmfrl.marketwidget.model.isKoreanSymbol
import com.tmfrl.marketwidget.model.setHolding
import com.tmfrl.marketwidget.work.AlertNotifier
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import com.tmfrl.marketwidget.model.EarningsEntry
import com.tmfrl.marketwidget.model.KIND_EQUITY
import com.tmfrl.marketwidget.model.MAX_EARNINGS
import com.tmfrl.marketwidget.model.addEarnings
import com.tmfrl.marketwidget.model.earningsStatusText
import com.tmfrl.marketwidget.model.earningsTickers
import com.tmfrl.marketwidget.model.isEarningsAdded
import com.tmfrl.marketwidget.model.removeEarnings
import com.tmfrl.marketwidget.model.restoreEarningsDefaults
import com.tmfrl.marketwidget.data.Repository
import com.tmfrl.marketwidget.data.SettingsStore
import com.tmfrl.marketwidget.data.TickerSearchClient
import com.tmfrl.marketwidget.model.BUILT_IN_NAMES
import com.tmfrl.marketwidget.model.CustomEntry
import com.tmfrl.marketwidget.model.CustomTicker
import com.tmfrl.marketwidget.model.MAX_CUSTOM
import com.tmfrl.marketwidget.model.TickerCandidate
import com.tmfrl.marketwidget.model.WidgetSettings
import com.tmfrl.marketwidget.model.addCustom
import com.tmfrl.marketwidget.model.builtInQuotes
import com.tmfrl.marketwidget.model.customId
import com.tmfrl.marketwidget.model.customStatusText
import com.tmfrl.marketwidget.model.isAdded
import com.tmfrl.marketwidget.model.mergeCandidates
import com.tmfrl.marketwidget.model.moveDown
import com.tmfrl.marketwidget.model.moveUp
import com.tmfrl.marketwidget.model.naverCodeFor
import com.tmfrl.marketwidget.model.orderedIds
import com.tmfrl.marketwidget.model.removeCustom
import com.tmfrl.marketwidget.model.resetOrder
import com.tmfrl.marketwidget.model.searchMessage
import com.tmfrl.marketwidget.model.searchReady
import com.tmfrl.marketwidget.model.setHidden
import com.tmfrl.marketwidget.model.shownCount
import com.tmfrl.marketwidget.model.withObjectParticle
import com.tmfrl.marketwidget.widget.redrawAllWidgets
import com.tmfrl.marketwidget.work.RefreshWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

// 위젯과 같은 어두운 색. 같은 앱으로 보이게 한다.
private val BACKGROUND = Color(0xFF111827)
private val TILE = Color(0xFF1B2433)
private val TEXT = Color(0xFFF3F4F6)
private val SUBTLE = Color(0xFF8B95A7)
private val ON = Color(0xFF4D8DFF)

private val COLORS = darkColorScheme(
    primary = ON,
    onPrimary = TEXT,
    background = BACKGROUND,
    onBackground = TEXT,
    surface = BACKGROUND,
    onSurface = TEXT,
    surfaceVariant = TILE,
    onSurfaceVariant = SUBTLE,
    surfaceContainerHigh = TILE,
    outline = SUBTLE,
)

/** 이 폭(dp) 이상이면 지표 목록과 종목 추가를 좌우 두 칸으로 놓는다(태블릿 가로). */
private const val TWO_PANE_DP = 840

/** 글자를 입력하고 이만큼 멈추면 자동으로 검색한다. */
private const val SEARCH_DELAY_MS = 400L

/** 다른 곳(갱신 작업)이 추가 종목 캐시를 고쳤는지 보는 간격. 화면이 보일 때만 본다. */
private const val STATUS_POLL_MS = 3_000L

/**
 * 설정 화면 상태와 동작. ViewModel 없이 화면 하나에서만 쓴다.
 * 켜기·순서·삭제·기본값은 바로 저장하고 위젯을 다시 그린다(저장 버튼 없음). 추가와 꺼 둔 추가 종목 켜기는 바로 받기도 시작한다.
 */
private class SettingsModel(
    private val context: Context,
    private val scope: CoroutineScope,
    val snackbar: SnackbarHostState,
) {
    private val store = SettingsStore.forContext(context)
    private val customRepository = CustomRepository.forContext(context)
    private val earningsRepository = EarningsRepository.forContext(context)

    var settings by mutableStateOf(WidgetSettings())
    /** 기본 지표(id, 이름). data.json 캐시가 있으면 그 순서·이름, 없으면 BUILT_IN_NAMES. */
    var builtIn by mutableStateOf(BUILT_IN_NAMES.toList())
    var entries by mutableStateOf(emptyMap<String, CustomEntry>())
    var query by mutableStateOf("")
    var results by mutableStateOf(emptyList<TickerCandidate>())
    var message by mutableStateOf<String?>(null)
    var searching by mutableStateOf(false)
    var checking by mutableStateOf(emptySet<String>())
    var confirmDelete by mutableStateOf<CustomTicker?>(null)
    var confirmReset by mutableStateOf(false)
    private var entriesStamp = -1L

    // 실적 일정(v1.9). 차트 종목 검색과 따로 검색하고 따로 저장한다.
    var earningsEntries by mutableStateOf(emptyMap<String, EarningsEntry>())
    var earningsQuery by mutableStateOf("")
    var earningsResults by mutableStateOf(emptyList<TickerCandidate>())
    var earningsMessage by mutableStateOf<String?>(null)
    var earningsSearching by mutableStateOf(false)
    var earningsChecking by mutableStateOf(emptySet<String>())
    private var earningsStamp = -1L
    val earningsFull: Boolean get() = earningsTickers(settings).size >= MAX_EARNINGS

    val builtInIds: List<String> get() = builtIn.map { it.first }
    val ids: List<String> get() = orderedIds(builtInIds, settings)
    val shown: Int get() = shownCount(builtInIds, settings)
    val full: Boolean get() = settings.custom.size >= MAX_CUSTOM

    fun nameOf(id: String): String =
        settings.custom.firstOrNull { it.id == id }?.name ?: builtIn.firstOrNull { it.first == id }?.second
            ?: compositesOf(settings).firstOrNull { it.id == id }?.name ?: id

    fun detailOf(id: String): String {
        compositesOf(settings).firstOrNull { it.id == id }?.let { c ->
            return "${nameOf(c.a)} ${opSymbol(c.op)} ${nameOf(c.b)} · 합성"
        }
        val ticker = settings.custom.firstOrNull { it.id == id } ?: return "$id · 기본"
        return "${ticker.symbol} · ${customStatusText(entries[id])}"
    }

    // 합성 지표(v1.10). 재료는 기본 지표와 추가 종목이다.
    var confirmDeleteComposite by mutableStateOf<Composite?>(null)
    var compositeA by mutableStateOf("KRW")
    var compositeOp by mutableStateOf("/")
    var compositeB by mutableStateOf("DXY")
    val compositeSources: List<String> get() = builtInIds + settings.custom.map { it.id }

    fun createComposite() {
        val c = makeComposite(compositeA, compositeOp, compositeB, nameOf(compositeA), nameOf(compositeB))
        when {
            compositeA == compositeB -> showMessage("서로 다른 두 지표를 고르세요")
            compositesOf(settings).any { it.id == c.id } -> showMessage("이미 있는 합성 지표입니다")
            compositesOf(settings).size >= MAX_COMPOSITES -> showMessage("합성 지표는 최대 ${MAX_COMPOSITES}개입니다")
            else -> {
                change { addComposite(it, c) }
                showMessage("${c.name} 타일을 만들었습니다")
            }
        }
    }

    fun deleteComposite(c: Composite) = change { removeComposite(it, c.id) }

    // 가격 알림(v1.11). 대상은 위젯의 모든 지표(합성 지표 포함)다.
    var alertQuote by mutableStateOf("GSPC")
    var alertKind by mutableStateOf(ALERT_ABOVE)
    var alertValue by mutableStateOf("")
    var canNotify by mutableStateOf(AlertNotifier.canNotify(context))
    val alertSources: List<String> get() = ids

    fun createAlert() {
        val value = alertValue.replace(",", "").trim().toDoubleOrNull()
        when {
            value == null || value <= 0 -> showMessage("0보다 큰 숫자를 넣으세요")
            settings.alerts.size >= MAX_ALERTS -> showMessage("알림은 최대 ${MAX_ALERTS}개입니다")
            else -> {
                // 알림이 바로 확인되도록 받기도 시작한다
                change(fetch = true) { addAlert(it, alertQuote, alertKind, value) }
                alertValue = ""
            }
        }
    }

    fun deleteAlert(id: String) = change { removeAlert(it, id) }

    fun enableAlert(id: String, on: Boolean) = change(fetch = on) { setAlertEnabled(it, id, on) }

    fun refreshPermission() {
        canNotify = AlertNotifier.canNotify(context)
    }

    fun restoreComposite(c: Composite) = change { addComposite(it, c) }

    suspend fun load() {
        // update는 옛 id(IXIC, ES, NQ)를 옮긴 설정을 저장까지 한다(v1.1). 옮길 것이 없으면 쓰지 않는다.
        val saved = try {
            store.update { it }
        } catch (e: IOException) {
            // 저장하지 못해도 화면은 옮긴 설정으로 연다. 다음 갱신이나 변경 때 다시 저장한다.
            withContext(Dispatchers.IO) { store.read() }
        }
        val quotes = withContext(Dispatchers.IO) { Repository.forContext(context).cached()?.quotes }
        settings = saved
        // 옛 data.json 캐시의 없어진 지표는 목록에 넣지 않는다
        quotes?.let(::builtInQuotes)?.takeIf { it.isNotEmpty() }?.let { list -> builtIn = list.map { it.id to it.name } }
        reloadEntries()
    }

    /** 추가 종목 캐시가 바뀌었으면 다시 읽는다(상태 문구 "HH:mm 받음"). */
    suspend fun reloadEntries() {
        val stamp = withContext(Dispatchers.IO) { customRepository.lastModified() }
        if (stamp == entriesStamp) return
        entriesStamp = stamp
        entries = withContext(Dispatchers.IO) { customRepository.entries().associateBy { it.id } }
    }

    /** 실적 일정 캐시가 바뀌었으면 다시 읽는다(상태 문구 "12/2(수) 06:00 발표"). */
    suspend fun reloadEarnings() {
        val stamp = withContext(Dispatchers.IO) { earningsRepository.lastModified() }
        if (stamp == earningsStamp) return
        earningsStamp = stamp
        earningsEntries = withContext(Dispatchers.IO) { earningsRepository.entries().associateBy { it.symbol } }
    }

    suspend fun autoSearchEarnings(text: String) {
        if (!searchReady(text)) {
            earningsResults = emptyList()
            earningsMessage = null
            return
        }
        delay(SEARCH_DELAY_MS)
        searchEarnings(text)
    }

    fun searchEarningsNow() {
        val text = earningsQuery
        if (text.isBlank()) return
        scope.launch { searchEarnings(text) }
    }

    private suspend fun searchEarnings(text: String) {
        earningsSearching = true
        try {
            val result = TickerSearchClient.search(text)
            earningsResults = mergeCandidates(result.naver.orEmpty(), result.yahoo.orEmpty())
            earningsMessage = searchMessage(text, result.naver, result.yahoo)
        } finally {
            earningsSearching = false
        }
    }

    /** 실적 일정에만 더한다(위젯 타일·차트는 생기지 않는다). 개별 주식만 된다. */
    fun addEarningsTicker(candidate: TickerCandidate) {
        if (candidate.symbol in earningsChecking) return
        earningsChecking = earningsChecking + candidate.symbol
        scope.launch {
            try {
                val check = TickerSearchClient.verify(candidate.symbol)
                when {
                    check == null -> showMessage("이 종목은 정보를 받을 수 없습니다")
                    check.kind != KIND_EQUITY -> showMessage("실적 일정은 개별 주식만 추가할 수 있습니다")
                    else -> {
                        val before = settings
                        settings = store.update { addEarnings(it, candidate.symbol, candidate.name) }
                        if (settings == before) return@launch
                        RefreshWorker.runOnce(context)
                        showMessage("${withObjectParticle(candidate.name)} 실적 일정에 추가했습니다")
                    }
                }
            } finally {
                earningsChecking = earningsChecking - candidate.symbol
            }
        }
    }

    fun removeEarningsTicker(symbol: String) = change { removeEarnings(it, symbol) }

    fun restoreEarnings() = change(fetch = true) { restoreEarningsDefaults(it) }

    /** 저장하고 위젯을 다시 그린다. fetch면 바로 받기도 시작한다. */
    private fun change(fetch: Boolean = false, transform: (WidgetSettings) -> WidgetSettings) {
        scope.launch {
            settings = store.update(transform)
            quietly { redrawAllWidgets(context) }
            if (fetch) RefreshWorker.runOnce(context)
        }
    }

    fun up(id: String) = change { moveUp(builtInIds, it, id) }

    fun down(id: String) = change { moveDown(builtInIds, it, id) }

    fun toggle(id: String, show: Boolean) {
        // 꺼 둔 추가 종목은 받지 않았으니 다시 켜면 바로 받는다
        val fetch = show && settings.custom.any { it.id == id }
        change(fetch) { setHidden(builtInIds, it, id, hidden = !show) }
    }

    fun delete(ticker: CustomTicker) = change { removeCustom(it, ticker.id) }

    fun reset() = change { resetOrder(it) }

    /** 큰 차트의 고점 대비 낙폭(MDD) 표시. 그리기만 바뀌어 다시 받지 않는다. */
    fun setShowDrawdown(show: Boolean) = change { it.copy(show_drawdown = show) }

    /** 국내 개별 종목 NXT 시간 포함. 시세와 오늘 차트가 바뀌므로 바로 다시 받는다. */
    fun setNxtHours(on: Boolean) = change(fetch = true) { it.copy(nxt_hours = on) }

    // v1.12 켜고 끄는 추가 정보. 프리·애프터는 기기가 받으므로 켜면 바로 받는다.
    fun setExtended(on: Boolean) = change(fetch = on) { it.copy(show_extended = on) }
    fun setInvestor(on: Boolean) = change { it.copy(show_investor = on) }
    fun setFearGreed(on: Boolean) = change { it.copy(show_fear_greed = on) }
    fun setHoldings(on: Boolean) = change { it.copy(show_holdings = on) }

    // 보유 입력 창
    var holdingTicker by mutableStateOf<CustomTicker?>(null)
    var holdingQuantity by mutableStateOf("")
    var holdingAverage by mutableStateOf("")

    fun openHolding(ticker: CustomTicker) {
        val current = settings.holdings.firstOrNull { it.id == ticker.id }
        holdingTicker = ticker
        holdingQuantity = current?.quantity?.let(::plainNumber).orEmpty()
        holdingAverage = current?.average?.let(::plainNumber).orEmpty()
    }

    fun saveHolding() {
        val ticker = holdingTicker ?: return
        val quantity = holdingQuantity.replace(",", "").trim().toDoubleOrNull() ?: 0.0
        val average = holdingAverage.replace(",", "").trim().toDoubleOrNull() ?: 0.0
        holdingTicker = null
        change { setHolding(it, ticker.id, quantity, average) }
    }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    /** 검색어가 바뀌면 0.4초 기다렸다가 검색한다. 그사이 또 바뀌면 이 호출은 취소된다. */
    suspend fun autoSearch(text: String) {
        if (!searchReady(text)) {
            results = emptyList()
            message = null
            return
        }
        delay(SEARCH_DELAY_MS)
        search(text)
    }

    fun searchNow() {
        val text = query
        if (text.isBlank()) return
        scope.launch { search(text) }
    }

    private suspend fun search(text: String) {
        searching = true
        try {
            val result = TickerSearchClient.search(text)
            results = mergeCandidates(result.naver.orEmpty(), result.yahoo.orEmpty())
            message = searchMessage(text, result.naver, result.yahoo)
        } finally {
            searching = false
        }
    }

    fun add(candidate: TickerCandidate) {
        if (candidate.symbol in checking) return
        checking = checking + candidate.symbol
        scope.launch {
            try {
                val check = TickerSearchClient.verify(candidate.symbol)
                if (check == null) {
                    showMessage("이 종목은 시세를 받을 수 없습니다")
                    return@launch
                }
                val ticker = CustomTicker(
                    id = customId(candidate.symbol),
                    symbol = candidate.symbol,
                    name = candidate.name,
                    kind = check.kind,
                    naver_code = naverCodeFor(candidate.symbol, check.kind),
                )
                val before = settings
                settings = store.update { addCustom(it, ticker) }
                if (settings == before) return@launch
                // 값이 빈 타일이 바로 생기고, 받기 작업이 끝나면 값과 차트가 채워진다
                quietly { redrawAllWidgets(context) }
                RefreshWorker.runOnce(context)
                showMessage("${withObjectParticle(ticker.name)} 추가했습니다. 위젯에 곧 나타납니다")
            } finally {
                checking = checking - candidate.symbol
            }
        }
    }

    private suspend fun quietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 위젯이 없거나 다시 그리기에 실패해도 설정은 저장되어 있고 다음 갱신 때 반영된다
        }
    }
}

@Composable
fun SettingsScreen(lifecycle: Lifecycle, onAddWidget: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val model = remember { SettingsModel(context, scope, SnackbarHostState()) }

    LaunchedEffect(Unit) {
        model.load()
        // 화면이 보이는 동안 갱신 작업이 끝났는지 보고 상태 문구를 고친다
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                model.reloadEntries()
                model.reloadEarnings()
                delay(STATUS_POLL_MS)
            }
        }
    }
    LaunchedEffect(model.query) { model.autoSearch(model.query) }
    LaunchedEffect(model.earningsQuery) { model.autoSearchEarnings(model.earningsQuery) }

    MaterialTheme(colorScheme = COLORS) {
        Scaffold(
            containerColor = BACKGROUND,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(model.snackbar) },
        ) { padding ->
            val wide = LocalConfiguration.current.screenWidthDp >= TWO_PANE_DP
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                Text(
                    "경제지표 설정",
                    color = TEXT,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                if (wide) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            optionItems(model)
                            indicatorItems(model)
                            compositeItems(model)
                            alertItems(model)
                        }
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            searchItems(model)
                            item { Spacer(Modifier.height(24.dp)) }
                            earningsItems(model)
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        optionItems(model)
                        indicatorItems(model)
                        compositeItems(model)
                        alertItems(model)
                        item { Spacer(Modifier.height(24.dp)) }
                        searchItems(model)
                        item { Spacer(Modifier.height(24.dp)) }
                        earningsItems(model)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Button(onClick = onAddWidget) { Text("홈 화면에 위젯 추가") }
                }
            }
            ConfirmDialogs(model)
        }
    }
}

/** 표시 설정(v1.3). 바로 저장하고 위젯을 다시 그린다. */
private fun LazyListScope.optionItems(model: SettingsModel) {
    item(key = "options") {
        Text("표시", color = TEXT, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        OptionRow(
            label = "고점 대비 낙폭(MDD) 표시",
            detail = "큰 차트의 낙폭 줄, 낙폭 차트, 최대 낙폭 구간",
            checked = model.settings.show_drawdown,
            onChange = { model.setShowDrawdown(it) },
        )
        OptionRow(
            label = "국내주식 NXT 시간(08:00~20:00) 포함",
            detail = "추가한 국내 종목에 넥스트레이드 프리·애프터마켓 시세 반영",
            checked = model.settings.nxt_hours,
            onChange = { model.setNxtHours(it) },
        )
        OptionRow(
            label = "미국 개별주 프리·애프터마켓",
            detail = "추가한 미국 주식 타일 아래에 장 전·장 후 가격과 등락",
            checked = model.settings.show_extended,
            onChange = { model.setExtended(it) },
        )
        OptionRow(
            label = "코스피·코스닥 투자자별 순매수",
            detail = "큰 차트 위에 외국인·기관·개인 순매수(억원, 네이버)",
            checked = model.settings.show_investor,
            onChange = { model.setInvestor(it) },
        )
        OptionRow(
            label = "공포·탐욕 지수 타일",
            detail = "CNN Fear & Greed(0~100)를 맨 뒤 타일로",
            checked = model.settings.show_fear_greed,
            onChange = { model.setFearGreed(it) },
        )
        OptionRow(
            label = "보유 종목 손익",
            detail = "추가 종목의 \"보유\"에 수량·평균 단가를 넣으면 타일에 손익(미국 주식은 원화 환산)",
            checked = model.settings.show_holdings,
            onChange = { model.setHoldings(it) },
        )
        HorizontalDivider(color = TILE)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun OptionRow(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 2.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = TEXT, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = SUBTLE, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun LazyListScope.indicatorItems(model: SettingsModel) {
    item(key = "indicator-header") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("위젯에 보일 지표", color = TEXT, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("켜짐 ${model.shown} / ${model.ids.size}", color = SUBTLE, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = { model.confirmReset = true }) { Text("기본값으로") }
        }
        if (model.shown <= 1) {
            Text("최소 1개는 켜 두어야 합니다", color = SUBTLE, fontSize = 13.sp)
        }
        Spacer(Modifier.height(4.dp))
    }
    val ids = model.ids
    items(ids, key = { it }) { id ->
        val index = ids.indexOf(id)
        val shown = id !in model.settings.hidden
        val ticker = model.settings.custom.firstOrNull { it.id == id }
        IndicatorRow(
            name = model.nameOf(id),
            detail = model.detailOf(id),
            shown = shown,
            canUp = index > 0,
            canDown = index < ids.lastIndex,
            // 마지막 하나 남은 켜진 지표는 끌 수 없다
            canToggle = !shown || model.shown > 1,
            onUp = { model.up(id) },
            onDown = { model.down(id) },
            onToggle = { model.toggle(id, it) },
            onDelete = ticker?.let { { model.confirmDelete = it } }
                ?: compositesOf(model.settings).firstOrNull { it.id == id }?.let { c -> { model.confirmDeleteComposite = c } },
            // v1.12 보유 입력(추가 종목만, 보유 손익을 켰을 때)
            onHolding = if (ticker != null && model.settings.show_holdings) ({ model.openHolding(ticker) }) else null,
        )
        HorizontalDivider(color = TILE)
    }
}

@Composable
private fun IndicatorRow(
    name: String, detail: String, shown: Boolean, canUp: Boolean, canDown: Boolean, canToggle: Boolean,
    onUp: () -> Unit, onDown: () -> Unit, onToggle: (Boolean) -> Unit, onDelete: (() -> Unit)?,
    onHolding: (() -> Unit)? = null,
) {
    val compact = PaddingValues(horizontal = 4.dp)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        TextButton(onClick = onUp, enabled = canUp, contentPadding = compact) { Text("▲") }
        TextButton(onClick = onDown, enabled = canDown, contentPadding = compact) { Text("▼") }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = TEXT, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = SUBTLE, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onHolding != null) {
            TextButton(onClick = onHolding, contentPadding = compact) { Text("보유") }
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete, contentPadding = compact) { Text("삭제") }
        }
        Switch(checked = shown, onCheckedChange = onToggle, enabled = canToggle)
    }
}

private fun LazyListScope.searchItems(model: SettingsModel) {
    item(key = "search-header") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("종목 추가", color = TEXT, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("${model.settings.custom.size} / 최대 $MAX_CUSTOM", color = SUBTLE, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = model.query,
                onValueChange = { model.query = it },
                placeholder = { Text("이름이나 코드 (예: 삼성전자, AAPL)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { model.searchNow() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { model.searchNow() }) { Text("검색") }
        }
        if (model.full) {
            Text("최대 ${MAX_CUSTOM}개까지 추가할 수 있습니다", color = SUBTLE, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        if (model.searching) {
            Text("검색 중…", color = SUBTLE, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        model.message?.let { Text(it, color = SUBTLE, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(4.dp))
    }
    items(model.results, key = { "result-${it.symbol}" }) { candidate ->
        val added = isAdded(model.settings, candidate.symbol)
        val checking = candidate.symbol in model.checking
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(candidate.name, color = TEXT, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${candidate.displayCode} · ${candidate.market}", color = SUBTLE, fontSize = 12.sp, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { model.add(candidate) },
                enabled = !added && !checking && !model.full,
            ) {
                Text(
                    when {
                        added -> "추가됨"
                        checking -> "확인 중"
                        else -> "추가"
                    },
                )
            }
        }
        HorizontalDivider(color = TILE)
    }
}

/**
 * 실적 일정(v1.9). 위젯 타일과 별개로 실적발표일만 일정 줄·목록에 넣는 종목. 기본 종목은 빼고 다시 넣을 수 있다.
 */
private fun LazyListScope.earningsItems(model: SettingsModel) {
    val tickers = earningsTickers(model.settings)
    item(key = "earnings-header") {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("실적 일정", color = TEXT, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("${tickers.size} / 최대 $MAX_EARNINGS", color = SUBTLE, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            if (model.settings.earnings_removed.isNotEmpty()) {
                OutlinedButton(onClick = { model.restoreEarnings() }) { Text("기본 종목 다시 넣기") }
            }
        }
        Text("일정에 실적발표일만 넣습니다. 위젯 타일은 생기지 않습니다.", color = SUBTLE, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = model.earningsQuery,
                onValueChange = { model.earningsQuery = it },
                placeholder = { Text("실적 일정에 넣을 종목 (예: 카카오, AMD)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { model.searchEarningsNow() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { model.searchEarningsNow() }) { Text("검색") }
        }
        if (model.earningsSearching) {
            Text("검색 중…", color = SUBTLE, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        model.earningsMessage?.let { Text(it, color = SUBTLE, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(4.dp))
    }
    items(model.earningsResults, key = { "earnings-result-${it.symbol}" }) { candidate ->
        val added = isEarningsAdded(model.settings, candidate.symbol)
        val checking = candidate.symbol in model.earningsChecking
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(candidate.name, color = TEXT, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${candidate.displayCode} · ${candidate.market}", color = SUBTLE, fontSize = 12.sp, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { model.addEarningsTicker(candidate) },
                enabled = !added && !checking && !model.earningsFull,
            ) {
                Text(
                    when {
                        added -> "추가됨"
                        checking -> "확인 중"
                        else -> "일정 추가"
                    },
                )
            }
        }
        HorizontalDivider(color = TILE)
    }
    items(tickers, key = { "earnings-${it.symbol}" }) { ticker ->
        val isDefault = DEFAULT_EARNINGS.any { it.symbol == ticker.symbol }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(ticker.name, color = TEXT, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${ticker.symbol}${if (isDefault) " · 기본" else ""} · ${earningsStatusText(ticker, model.earningsEntries[ticker.symbol])}",
                    color = SUBTLE,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { model.removeEarningsTicker(ticker.symbol) }) { Text("빼기") }
        }
        HorizontalDivider(color = TILE)
    }
}

/**
 * 합성 지표 만들기(v1.10). 지표 A, 연산, 지표 B를 골라 만들면 위젯에 "A÷B" 타일이 생긴다.
 * 위 목록에서 다른 지표처럼 켜고 끄고 순서를 바꾸고 지울 수 있다.
 */
private fun LazyListScope.compositeItems(model: SettingsModel) {
    item(key = "composite") {
        Spacer(Modifier.height(16.dp))
        Text("합성 지표 만들기", color = TEXT, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text("두 지표를 나누거나 곱해 타일 하나로 봅니다. 예: 원/달러 ÷ 달러인덱스", color = SUBTLE, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Picker(model.nameOf(model.compositeA), model.compositeSources.map { it to model.nameOf(it) }) { model.compositeA = it }
            Spacer(Modifier.width(4.dp))
            Picker(opSymbol(model.compositeOp), COMPOSITE_OPS.map { it to opSymbol(it) }) { model.compositeOp = it }
            Spacer(Modifier.width(4.dp))
            Picker(model.nameOf(model.compositeB), model.compositeSources.map { it to model.nameOf(it) }) { model.compositeB = it }
            Spacer(Modifier.weight(1f))
            Button(onClick = { model.createComposite() }) { Text("만들기") }
        }
        val removedDefaults = DEFAULT_COMPOSITES.filter { it.id in model.settings.composites_removed }
        removedDefaults.forEach { c ->
            OutlinedButton(onClick = { model.restoreComposite(c) }, modifier = Modifier.padding(top = 4.dp)) { Text("${c.name} 다시 넣기") }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = TILE)
    }
}

/**
 * 가격 알림(v1.11). 지표·조건·값을 고르면 조건을 처음 넘을 때 알림이 온다. 가격 조건은 큰 차트에 점선으로 보인다.
 */
private fun LazyListScope.alertItems(model: SettingsModel) {
    item(key = "alert-header") {
        Spacer(Modifier.height(16.dp))
        Text("가격 알림", color = TEXT, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "조건을 처음 넘을 때 한 번 알립니다. 화면이 꺼져 있으면 최대 30분 늦을 수 있습니다.",
            color = SUBTLE,
            fontSize = 12.sp,
        )
        if (!model.canNotify) PermissionButton(model)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Picker(model.nameOf(model.alertQuote), model.alertSources.map { it to model.nameOf(it) }) { model.alertQuote = it }
            Spacer(Modifier.width(4.dp))
            Picker(alertKindLabel(model.alertKind), ALERT_KINDS.map { it to alertKindLabel(it) }) { model.alertKind = it }
            Spacer(Modifier.width(4.dp))
            OutlinedTextField(
                value = model.alertValue,
                onValueChange = { model.alertValue = it },
                placeholder = { Text(if (model.alertKind == ALERT_ABOVE || model.alertKind == "below") "가격" else "%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            Button(onClick = { model.createAlert() }) { Text("추가") }
        }
    }
    items(model.settings.alerts, key = { "alert-${it.id}" }) { alert ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(
                alertText(alert, model.nameOf(alert.quoteId)),
                color = if (alert.enabled) TEXT else SUBTLE,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { model.deleteAlert(alert.id) }) { Text("삭제") }
            Switch(checked = alert.enabled, onCheckedChange = { model.enableAlert(alert.id, it) })
        }
        HorizontalDivider(color = TILE)
    }
}

/** 안드로이드 13+ 알림 허용 요청 버튼. */
@Composable
private fun PermissionButton(model: SettingsModel) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.refreshPermission() }
    OutlinedButton(
        onClick = { launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
        modifier = Modifier.padding(top = 4.dp),
    ) { Text("알림 허용하기") }
}

/** 누르면 고를 수 있는 목록이 펼쳐지는 버튼. */
@Composable
private fun Picker(label: String, choices: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = {
                    open = false
                    onPick(value)
                })
            }
        }
    }
}

@Composable
private fun ConfirmDialogs(model: SettingsModel) {
    model.confirmDelete?.let { ticker ->
        AlertDialog(
            onDismissRequest = { model.confirmDelete = null },
            text = { Text("${withObjectParticle(ticker.name)} 지울까요?") },
            confirmButton = {
                TextButton(onClick = {
                    model.confirmDelete = null
                    model.delete(ticker)
                }) { Text("지우기") }
            },
            dismissButton = { TextButton(onClick = { model.confirmDelete = null }) { Text("취소") } },
        )
    }
    model.holdingTicker?.let { ticker ->
        AlertDialog(
            onDismissRequest = { model.holdingTicker = null },
            title = { Text("${ticker.name} 보유") },
            text = {
                Column {
                    OutlinedTextField(
                        value = model.holdingQuantity,
                        onValueChange = { model.holdingQuantity = it },
                        label = { Text("수량") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        value = model.holdingAverage,
                        onValueChange = { model.holdingAverage = it },
                        label = { Text(if (isKoreanSymbol(ticker.symbol)) "평균 단가(원)" else "평균 단가(달러)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Text("비우거나 0을 넣으면 보유를 지웁니다", color = SUBTLE, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { model.saveHolding() }) { Text("저장") } },
            dismissButton = { TextButton(onClick = { model.holdingTicker = null }) { Text("취소") } },
        )
    }
    model.confirmDeleteComposite?.let { c ->
        AlertDialog(
            onDismissRequest = { model.confirmDeleteComposite = null },
            text = { Text("${c.name} 타일을 지울까요?") },
            confirmButton = {
                TextButton(onClick = {
                    model.confirmDeleteComposite = null
                    model.deleteComposite(c)
                }) { Text("지우기") }
            },
            dismissButton = { TextButton(onClick = { model.confirmDeleteComposite = null }) { Text("취소") } },
        )
    }
    if (model.confirmReset) {
        AlertDialog(
            onDismissRequest = { model.confirmReset = false },
            text = { Text("순서를 처음대로 되돌리고 모든 지표를 켭니다. 추가한 종목은 그대로 둡니다.") },
            confirmButton = {
                TextButton(onClick = {
                    model.confirmReset = false
                    model.reset()
                }) { Text("기본값으로") }
            },
            dismissButton = { TextButton(onClick = { model.confirmReset = false }) { Text("취소") } },
        )
    }
}

/** 입력 칸에 다시 보일 숫자. 정수면 소수점을 뺀다. */
private fun plainNumber(value: Double): String =
    if (value == Math.floor(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()
