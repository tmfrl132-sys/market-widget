"""Yahoo 차트 API에서 시세를 가져온다."""

import logging
import statistics
import time
from datetime import datetime, timezone
from urllib.parse import quote
from zoneinfo import ZoneInfo

import requests

from collector.config import (ALWAYS_OPEN, BIG_MOVE_BASE, BIG_MOVE_DAYS, BIG_MOVE_FACTOR, EVENT_MIN_DEPTH, HTTP_TIMEOUT, MARKET_EVENTS, MARKET_TZ,
                              MAX_POINTS, NO_DRAWDOWN, RETRIES, SYMBOLS)

log = logging.getLogger(__name__)

CHART_URL = "https://query1.finance.yahoo.com/v8/finance/chart/{symbol}?range={range}&interval={interval}"
# range=max는 간격을 3개월까지 멋대로 늘리고, 주봉·월봉에는 잘못된 값이 섞여 있어 날짜를 지정해 일봉을 받는다
MAX_URL = "https://query1.finance.yahoo.com/v8/finance/chart/{symbol}?period1=0&period2={now}&interval=1d"
OLD_APP_CHART_POINTS = 63  # v0.3.0 이하 앱이 읽는 chart(3개월)
HEADERS = {"User-Agent": "Mozilla/5.0"}


def parse_chart(payload: dict) -> tuple[float, float | None, list[float]]:
    """(현재값, 전일 종가, 최근 5개 종가)를 돌려준다. 전일 종가를 알 수 없으면 None이다."""
    result = payload["chart"]["result"][0]
    meta = result["meta"]
    offset = meta.get("gmtoffset", 0)
    rows = list(zip(result["timestamp"], result["indicators"]["quote"][0]["close"]))
    # 시장 현지 날짜가 쉬는 날(토·일, 성탄절·새해 첫날)인 빈 봉(달러인덱스 일요일 봉, 원/달러 12/25 봉)은 건너뛴다.
    # 그 밖의 평일 빈 봉은 남겨 등락률을 비운다.
    rows = [(ts, c) for ts, c in rows if c is not None or not _closed_day(_local_date(ts, offset))]
    closes = [c for _, c in rows if c is not None]
    price = meta.get("regularMarketPrice") or closes[-1]
    market_time = meta.get("regularMarketTime")
    if market_time is None:
        prev_close = closes[-2]
    else:
        # 마지막 봉이 시세 시각과 같은 날이면 그 앞 봉이 전일 종가이고, 아니면 마지막 봉이 전일 종가다.
        # 그 봉이 비어 있으면 더 앞 종가와 비교하지 않는다. 전전일 종가와 비교하면 등락률이 틀린다.
        last_is_today = _local_date(rows[-1][0], offset) == _local_date(market_time, offset)
        prev_close = rows[-2][1] if last_is_today else rows[-1][1]
    return price, prev_close, closes[-5:]


def big_move_pct(id_: str, closes: list[float]) -> float:
    """큰 움직임 강조 기준(%). max(기본값, 배수 x 최근 60거래일 하루 등락폭 절댓값의 중앙값), 소수 첫째 자리."""
    base = BIG_MOVE_BASE[id_]
    if len(closes) < BIG_MOVE_DAYS + 1:
        return base
    tail = closes[-(BIG_MOVE_DAYS + 1):]
    moves = [abs(b / a - 1) * 100 for a, b in zip(tail, tail[1:])]
    return round(max(base, BIG_MOVE_FACTOR * statistics.median(moves)), 1)


def chart_closes(payload: dict) -> list[float]:
    """위젯 차트용 종가 (null 제외, 소수 둘째 자리)."""
    closes = payload["chart"]["result"][0]["indicators"]["quote"][0]["close"]
    return [round(c, 2) for c in closes if c is not None]


def chart_ohlc(payload: dict) -> dict:
    """캔들 차트용 일봉 시가·고가·저가(v1.7). chart_closes와 같은 봉(null 종가 제외)과 1:1이고 소수 둘째 자리다.
    값이 없거나 목록 길이가 다르면 그 봉은 종가로 채운다. 고가·저가는 시가·종가를 감싸도록 넓힌다."""
    bars = payload["chart"]["result"][0]["indicators"]["quote"][0]
    closes = bars["close"]

    def column(key: str) -> list:
        values = bars.get(key) or []
        return values if len(values) == len(closes) else [None] * len(closes)

    opens, highs, lows = column("open"), column("high"), column("low")
    out = {"daily_open": [], "daily_high": [], "daily_low": []}
    for c, o, h, l in zip(closes, opens, highs, lows):
        if c is None:
            continue
        o = c if o is None else o
        h = max(c, o) if h is None else max(h, c, o)
        l = min(c, o) if l is None else min(l, c, o)
        out["daily_open"].append(round(o, 2))
        out["daily_high"].append(round(h, 2))
        out["daily_low"].append(round(l, 2))
    return out


def chart_volumes(payload: dict) -> list[float]:
    """거래량(v1.7). chart_closes와 같은 봉과 1:1이고, 값이 없거나 목록 길이가 다르면 0이다(환율·금리는 Yahoo에 거래량이 없다)."""
    bars = payload["chart"]["result"][0]["indicators"]["quote"][0]
    closes = bars["close"]
    volumes = bars.get("volume") or []
    if len(volumes) != len(closes):
        volumes = [None] * len(closes)
    return [float(v or 0) for c, v in zip(closes, volumes) if c is not None]


def chart_dates(payload: dict) -> list[str]:
    """chart_closes와 같은 봉의 시장 현지 날짜(YYYY-MM-DD). null 종가 봉은 날짜도 뺀다."""
    result = payload["chart"]["result"][0]
    to_date = _bar_date_fn(result["meta"])
    closes = result["indicators"]["quote"][0]["close"]
    return [to_date(ts).isoformat() for ts, c in zip(result["timestamp"], closes) if c is not None]


# 세계 시장이 함께 쉬어 Yahoo가 빈 봉을 두는 날(월, 일). 이날 빈 봉은 주말처럼 건너뛴다(v1.12.1)
GLOBAL_HOLIDAYS = {(12, 25), (1, 1)}


def _closed_day(day) -> bool:
    return day.weekday() >= 5 or (day.month, day.day) in GLOBAL_HOLIDAYS


def _local_date(ts: int, offset: int):
    return datetime.fromtimestamp(ts + offset, timezone.utc).date()


def _bar_date_fn(meta: dict):
    """봉 시각 -> 시장 현지 날짜 함수. gmtoffset은 지금의 오프셋 하나뿐이라 서머타임 기간의 과거 봉이 하루 어긋난다.
    그래서 exchangeTimezoneName으로 봉마다 계산하고, 이름이 없거나 모르는 시간대면 gmtoffset으로 대체한다."""
    offset = meta.get("gmtoffset", 0)
    name = meta.get("exchangeTimezoneName")
    zone = None
    if isinstance(name, str) and name:
        try:
            zone = ZoneInfo(name)
        except Exception:  # 모르는 이름, 잘못된 형식, 시간대 자료 없음 모두 대체 경로로 간다
            log.warning("알 수 없는 시간대 %r, gmtoffset으로 대체", name)
    if zone is None:
        return lambda ts: _local_date(ts, offset)
    return lambda ts: datetime.fromtimestamp(ts, zone).date()


def drawdowns(closes: list[float]) -> list[float]:
    """날마다 그때까지의 고점 대비 낙폭(%). 마이너스 유가 때문에 -100 아래는 -100으로 막는다."""
    peak = closes[0]
    result = []
    for close in closes:
        peak = max(peak, close)
        result.append(max(-100.0, (close / peak - 1) * 100) if peak > 0 else 0.0)
    return result


def _bucket_size(count: int) -> int:
    """묶음 크기. 묶음마다 2점에 처음·마지막 값까지 더해도 MAX_POINTS를 넘지 않게 한다."""
    if count <= MAX_POINTS:
        return 1
    return -(-count // ((MAX_POINTS - 2) // 2))


def thin_indices(closes: list[float]) -> list[int]:
    """차트용으로 남길 점의 위치. 묶음의 최저·최고를 시간 순서로 남겨 고점과 바닥이 사라지지 않게 하고, 처음·마지막 점은 지킨다.
    처음·마지막 점이 묶음 점과 겹치면 같은 위치가 두 번 들어간다."""
    size = _bucket_size(len(closes))
    if size == 1:
        return list(range(len(closes)))
    picks = [0]
    for start in range(0, len(closes), size):
        chunk = closes[start:start + size]
        low, high = chunk.index(min(chunk)), chunk.index(max(chunk))
        picks += [start + i for i in sorted({low, high})]
    picks.append(len(closes) - 1)
    return picks


def thin_closes(closes: list[float]) -> list[float]:
    """thin_indices가 고른 위치의 값."""
    return [closes[i] for i in thin_indices(closes)]


def drawdown_episode(closes: list[float]) -> tuple[int, int, int | None, float] | None:
    """최대 낙폭 구간 (고점 위치, 바닥 위치, 회복 위치, 깊이). 낙폭이 없으면 None.
    같은 값의 고점은 나중 위치로 갱신하고, 같은 깊이의 바닥은 처음 위치를 지킨다. 회복은 바닥 뒤 처음 고점 종가 이상이 된 위치다."""
    if not closes:
        return None
    peak, peak_i = closes[0], 0
    best, trough, best_peak = 0.0, None, None
    for i, close in enumerate(closes):
        if close >= peak:
            peak, peak_i = close, i
        depth = max(-100.0, (close / peak - 1) * 100) if peak > 0 else 0.0
        if depth < best:
            best, trough, best_peak = depth, i, peak_i
    if trough is None:
        return None
    recovery = next((k for k in range(trough + 1, len(closes)) if closes[k] >= closes[best_peak]), None)
    return best_peak, trough, recovery, round(best, 1)


def max_picks(closes: list[float], extras: list[int]) -> list[int]:
    """thin_indices에 extras 중 빠진 위치를 정렬 위치에 더한다. thin_indices가 만든 중복은 그대로 둔다."""
    picks = thin_indices(closes)
    present = set(picks)
    for extra in sorted(set(extras)):
        if extra not in present:
            picks.append(extra)
            present.add(extra)
    picks.sort()
    return picks


def _event_deepest(id_: str, dates: list, depths: list[float], size: int) -> list[tuple[dict, int]]:
    """사건 표시와 그 사건 최저점의 전체 일봉 위치. index는 max_drawdowns 안의 위치다."""
    marks = []
    for label, start, end, symbols in MARKET_EVENTS:
        if id_ not in symbols:
            continue
        window = [i for i, d in enumerate(dates) if start <= d.isoformat() <= end]
        if not window:
            continue
        deepest = min(window, key=lambda i: depths[i])
        if depths[deepest] <= EVENT_MIN_DEPTH:
            marks.append(({"label": label, "index": deepest // size, "depth": round(depths[deepest], 1),
                           "date": dates[deepest].isoformat()}, deepest))
    return marks


def event_marks(id_: str, dates: list, depths: list[float], size: int) -> list[dict]:
    """낙폭 차트에 표시할 사건. index는 max_drawdowns 안의 위치, date는 최저점 날짜다."""
    return [mark for mark, _ in _event_deepest(id_, dates, depths, size)]


def max_fields(payload: dict, with_drawdown: bool, id_: str = "") -> dict:
    """전체 기간 차트와 고점·MDD. 낙폭은 일봉 전체로 계산하고 차트 점만 줄인다.
    낙폭 지표는 MDD 고점·바닥·회복과 사건 최저점 위치를 차트 점에 반드시 넣는다."""
    result = payload["chart"]["result"][0]
    bars = [(ts, c) for ts, c in zip(result["timestamp"], result["indicators"]["quote"][0]["close"])
            if c is not None]
    closes = [c for _, c in bars]
    offset = result["meta"].get("gmtoffset", 0)  # max_start, event_marks는 기존대로 이 오프셋을 쓴다
    to_date = _bar_date_fn(result["meta"])
    size = _bucket_size(len(closes))
    chunks = range(0, len(closes), size)
    fields = {
        "max_closes": [], "max_dates": [], "max_depths": [],
        "max_drawdowns": [],
        "max_events": [],
        "max_start": _local_date(bars[0][0], offset).year,
        "peak": None,
        "mdd": None,
        "mdd_peak_date": None, "mdd_trough_date": None, "mdd_recovery_date": None,
    }
    extras: list[int] = []
    if with_drawdown:
        depths = drawdowns(closes)
        episode = drawdown_episode(closes)
        if episode:
            extras += [i for i in episode[:3] if i is not None]
        found = _event_deepest(id_, [_local_date(ts, offset) for ts, _ in bars], depths, size)
        extras += [deepest for _, deepest in found]
        # 묶음의 가장 깊은 값을 써서 MDD 바닥이 차트에서 사라지지 않게 한다(옛 앱용)
        fields["max_drawdowns"] = [round(min(depths[i:i + size]), 1) for i in chunks]
        # 사건 날짜는 max_dates와 같은 날짜 함수로 만들어 max_dates 안에 있게 한다
        fields["max_events"] = [{**mark, "date": to_date(bars[deepest][0]).isoformat()} for mark, deepest in found]
        fields["peak"] = round(max(closes), 2)
        fields["mdd"] = round(min(depths), 1)
        if episode:
            fields["mdd_peak_date"] = to_date(bars[episode[0]][0]).isoformat()
            fields["mdd_trough_date"] = to_date(bars[episode[1]][0]).isoformat()
            if episode[2] is not None:
                fields["mdd_recovery_date"] = to_date(bars[episode[2]][0]).isoformat()
    picks = max_picks(closes, extras)
    fields["max_closes"] = [round(closes[i], 2) for i in picks]
    fields["max_dates"] = [to_date(bars[i][0]).isoformat() for i in picks]
    if with_drawdown:
        fields["max_depths"] = [round(depths[i], 1) for i in picks]
    return fields


def _get_chart(symbol: str, get, range_: str = "1y", interval: str = "1d") -> dict:
    return _get_json(CHART_URL.format(symbol=quote(symbol), range=range_, interval=interval), get)


def _get_json(url: str, get) -> dict:
    for attempt in range(RETRIES):
        try:
            resp = get(url, headers=HEADERS, timeout=HTTP_TIMEOUT)
            resp.raise_for_status()
            return resp.json()
        except requests.RequestException:
            if attempt == RETRIES - 1:
                raise
            time.sleep(1)


def _kept(prev_item: dict, values_key: str, dates_key: str) -> tuple[list, list]:
    """직전 값과 날짜. 날짜가 없거나 길이가 어긋나면 날짜만 비워 둔다(위젯은 날짜가 없으면 눈금을 안 그린다)."""
    values = prev_item.get(values_key, [])
    dates = prev_item.get(dates_key, [])
    return values, (dates if len(dates) == len(values) else [])


def _fetch_weekly(symbol: str, get, prev_item: dict) -> dict:
    """5년 주봉. 실패해도 시세는 살리고 직전 주봉과 날짜를 그대로 쓴다."""
    try:
        payload = _get_chart(symbol, get, "5y", "1wk")
        return {"weekly": chart_closes(payload), "weekly_dates": chart_dates(payload), "weekly_volume": chart_volumes(payload)}
    except (requests.RequestException, KeyError, IndexError, TypeError, ValueError) as e:
        log.warning("%s 주봉 실패: %s", symbol, e)
        values, dates = _kept(prev_item, "weekly", "weekly_dates")
        volume = prev_item.get("weekly_volume", [])
        return {"weekly": values, "weekly_dates": dates, "weekly_volume": volume if len(volume) == len(values) else []}


def _fetch_max(id_: str, symbol: str, get, prev_item: dict) -> dict:
    """전체 기간. 실패해도 시세는 살리고 직전 값을 그대로 쓴다."""
    try:
        url = MAX_URL.format(symbol=quote(symbol), now=int(time.time()))
        return max_fields(_get_json(url, get), id_ not in NO_DRAWDOWN, id_)
    except (requests.RequestException, KeyError, IndexError, TypeError, ValueError) as e:
        log.warning("%s 전체 기간 실패: %s", symbol, e)
        values, dates = _kept(prev_item, "max_closes", "max_dates")
        depths = prev_item.get("max_depths", [])
        if len(depths) != len(values):  # 점이 어긋난 낙폭은 비운다. 위젯이 max_closes로 대신 계산한다
            depths = []
        return {
            "max_closes": values,
            "max_dates": dates,
            "max_depths": depths,
            "max_drawdowns": prev_item.get("max_drawdowns", []),
            "max_events": prev_item.get("max_events", []),
            "max_start": prev_item.get("max_start"),
            "peak": prev_item.get("peak"),
            "mdd": prev_item.get("mdd"),
            "mdd_peak_date": prev_item.get("mdd_peak_date"),
            "mdd_trough_date": prev_item.get("mdd_trough_date"),
            "mdd_recovery_date": prev_item.get("mdd_recovery_date"),
        }


def fetch_quotes(prev: dict[str, dict], get=requests.get) -> list[dict]:
    """설정된 시세를 모두 가져온다. 실패한 항목은 직전 값에 stale 표시를 붙인다."""
    items = []
    for id_, name, symbol in SYMBOLS:
        try:
            payload = _get_chart(symbol, get)
            price, prev_close, history = parse_chart(payload)
            change = None if prev_close is None else round(price - prev_close, 2)
            change_pct = None if prev_close is None else round((price - prev_close) / prev_close * 100, 2)
            daily = chart_closes(payload)
            items.append({
                "id": id_, "name": name, "price": price,
                "change": change,
                "change_pct": change_pct,
                "history": history,
                "chart": daily[-OLD_APP_CHART_POINTS:],
                "daily": daily,
                "daily_dates": chart_dates(payload),
                **chart_ohlc(payload),
                "daily_volume": chart_volumes(payload),
                **_fetch_weekly(symbol, get, prev.get(id_, {})),
                **_fetch_max(id_, symbol, get, prev.get(id_, {})),
                "big_move_pct": big_move_pct(id_, daily),
                "market_tz": MARKET_TZ[id_],
                "always_open": id_ in ALWAYS_OPEN,
                "stale": False,
            })
        except (requests.RequestException, KeyError, IndexError, TypeError, ValueError) as e:
            log.warning("%s 시세 실패: %s", symbol, e)
            old = prev.get(id_)
            if old:
                items.append({"daily_dates": [], "weekly_dates": [], "max_dates": [], "max_depths": [],
                              "mdd_peak_date": None, "mdd_trough_date": None, "mdd_recovery_date": None, **old,
                              "big_move_pct": old.get("big_move_pct") or BIG_MOVE_BASE[id_],
                              "market_tz": MARKET_TZ[id_], "always_open": id_ in ALWAYS_OPEN,
                              "stale": True})
            else:
                items.append({"id": id_, "name": name, "price": None, "change": None,
                              "change_pct": None, "history": [], "chart": [],
                              "daily": [], "daily_dates": [], "weekly": [], "weekly_dates": [],
                              "max_closes": [], "max_dates": [], "max_depths": [], "max_drawdowns": [],
                              "max_events": [], "max_start": None, "peak": None, "mdd": None,
                              "mdd_peak_date": None, "mdd_trough_date": None, "mdd_recovery_date": None,
                              "big_move_pct": BIG_MOVE_BASE[id_], "market_tz": MARKET_TZ[id_],
                              "always_open": id_ in ALWAYS_OPEN, "stale": True})
    return items
