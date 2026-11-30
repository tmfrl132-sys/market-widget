"""보조 데이터(v1.12): CNN 공포·탐욕 지수, 네이버 코스피·코스닥 투자자별 순매수. 실패하면 직전 값을 쓴다."""

import logging
from datetime import datetime, timezone
from zoneinfo import ZoneInfo

import requests

from collector.config import HTTP_TIMEOUT

log = logging.getLogger(__name__)

FEAR_GREED_URL = "https://production.dataviz.cnn.io/index/fearandgreed/graphdata"
# CNN은 브라우저가 아닌 요청을 418로 막는다
BROWSER_HEADERS = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36",
    "Accept": "application/json, text/plain, */*",
    "Referer": "https://edition.cnn.com/",
}
INVESTOR_URL = "https://m.stock.naver.com/api/index/{code}/integration"
INVESTOR_CODES = {"KS11": "KOSPI", "KQ11": "KOSDAQ"}
NEW_YORK = ZoneInfo("America/New_York")
SEOUL = ZoneInfo("Asia/Seoul")
HISTORY_DAYS = 260


def parse_fear_greed(payload: dict) -> dict | None:
    """CNN graphdata 응답에서 현재 점수·등급·전일 점수와 최근 1년 일별 점수를 뽑는다. 형식이 다르면 None."""
    now = payload.get("fear_and_greed") or {}
    score = now.get("score")
    if not isinstance(score, (int, float)):
        return None
    points = (payload.get("fear_and_greed_historical") or {}).get("data") or []
    by_day: dict[str, float] = {}
    for p in points:
        x, y = p.get("x"), p.get("y")
        if isinstance(x, (int, float)) and isinstance(y, (int, float)):
            day = datetime.fromtimestamp(x / 1000, timezone.utc).astimezone(NEW_YORK).date().isoformat()
            by_day[day] = round(float(y), 1)  # 같은 날이면 마지막 값
    days = sorted(by_day)[-HISTORY_DAYS:]
    prev = now.get("previous_close")
    return {
        "score": round(float(score), 1),
        "rating": str(now.get("rating") or ""),
        "previous_close": round(float(prev), 1) if isinstance(prev, (int, float)) else None,
        "history": [by_day[d] for d in days],
        "dates": days,
    }


def fetch_fear_greed(prev: dict | None, get=requests.get) -> dict | None:
    try:
        resp = get(FEAR_GREED_URL, headers=BROWSER_HEADERS, timeout=HTTP_TIMEOUT)
        resp.raise_for_status()
        parsed = parse_fear_greed(resp.json())
        if parsed is None:
            raise ValueError("형식이 다름")
        log.info("공포·탐욕 %s (%s), 일별 %d개", parsed["score"], parsed["rating"], len(parsed["history"]))
        return parsed
    except (requests.RequestException, ValueError, TypeError, AttributeError) as e:
        log.warning("공포·탐욕 실패: %s", e)
        return prev


def _number(text) -> float | None:
    """'+1,234' 같은 문자열을 수로. 읽을 수 없으면 None."""
    if isinstance(text, (int, float)):
        return float(text)
    if not isinstance(text, str):
        return None
    cleaned = text.replace(",", "").replace("+", "").strip()
    try:
        return float(cleaned)
    except ValueError:
        return None


def _find_deal_rows(node) -> list[dict]:
    """응답 어디에 있든 foreignValue·institutionalValue를 가진 객체 목록을 찾는다(구조가 조금 바뀌어도 읽게)."""
    if isinstance(node, list):
        if node and all(isinstance(x, dict) and "foreignValue" in x and "institutionalValue" in x for x in node):
            return node
        for x in node:
            found = _find_deal_rows(x)
            if found:
                return found
    elif isinstance(node, dict):
        for value in node.values():
            found = _find_deal_rows(value)
            if found:
                return found
    return []


def parse_investor(payload) -> dict | None:
    """네이버 지수 integration 응답에서 가장 최근 날의 외국인·기관·개인 순매수(억원)를 뽑는다. 없으면 None."""
    rows = _find_deal_rows(payload)
    if not rows:
        return None
    rows = sorted(rows, key=lambda r: str(r.get("bizdate") or ""), reverse=True)
    latest = rows[0]
    foreign = _number(latest.get("foreignValue"))
    institution = _number(latest.get("institutionalValue"))
    if foreign is None or institution is None:
        return None
    day = str(latest.get("bizdate") or "")
    date = f"{day[:4]}-{day[4:6]}-{day[6:8]}" if len(day) == 8 and day.isdigit() else None
    return {
        "date": date,
        "foreign": foreign,
        "institution": institution,
        "individual": _number(latest.get("personalValue")),
    }


def fetch_investors(prev_quotes: dict[str, dict], get=requests.get) -> dict[str, dict]:
    """코스피·코스닥 투자자별 순매수. 실패한 지수는 직전 값을 쓰고, 없으면 뺀다."""
    out = {}
    for id_, code in INVESTOR_CODES.items():
        try:
            resp = get(INVESTOR_URL.format(code=code), headers=BROWSER_HEADERS, timeout=HTTP_TIMEOUT)
            resp.raise_for_status()
            parsed = parse_investor(resp.json())
            if parsed is None:
                raise ValueError("투자자 순매수 항목 없음")
            log.info("%s 순매수 %s: 외국인 %s, 기관 %s, 개인 %s", code, parsed["date"], parsed["foreign"],
                     parsed["institution"], parsed["individual"])
            out[id_] = parsed
        except (requests.RequestException, ValueError, TypeError, AttributeError) as e:
            log.warning("%s 순매수 실패: %s", code, e)
            old = (prev_quotes.get(id_) or {}).get("investor")
            if old:
                out[id_] = old
    return out
