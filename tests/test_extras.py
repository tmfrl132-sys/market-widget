from collector import extras


class FakeResponse:
    def __init__(self, payload, status=200):
        self.payload = payload
        self.status = status

    def raise_for_status(self):
        if self.status != 200:
            import requests
            raise requests.HTTPError(str(self.status))

    def json(self):
        return self.payload


CNN = {
    "fear_and_greed": {"score": 62.4571, "rating": "greed", "previous_close": 58.2, "previous_1_week": 40.0},
    "fear_and_greed_historical": {"data": [
        # 뉴욕 11/27 16:00·17:00(같은 날이면 마지막 값), 11/28 16:00
        {"x": 1795813200000, "y": 50.0, "rating": "neutral"},
        {"x": 1795816800000, "y": 51.26, "rating": "neutral"},
        {"x": 1795899600000, "y": 58.2, "rating": "greed"},
    ]},
}


def test_parse_fear_greed():
    fg = extras.parse_fear_greed(CNN)
    assert fg["score"] == 62.5
    assert fg["rating"] == "greed"
    assert fg["previous_close"] == 58.2
    assert fg["dates"] == ["2026-11-27", "2026-11-28"]
    assert fg["history"] == [51.3, 58.2]
    assert extras.parse_fear_greed({}) is None


def test_fetch_fear_greed_keeps_previous_on_failure():
    prev = {"score": 1.0}
    assert extras.fetch_fear_greed(prev, get=lambda *a, **k: FakeResponse({}, 418)) == prev
    assert extras.fetch_fear_greed(None, get=lambda *a, **k: FakeResponse(CNN))["score"] == 62.5


NAVER = {"totalInfos": [], "dealTrendInfos": [
    {"bizdate": "20261127", "personalValue": "+1,234", "foreignValue": "-2,345", "institutionalValue": "+1,000"},
    {"bizdate": "20261128", "personalValue": "-500", "foreignValue": "+3,210", "institutionalValue": "-2,700"},
]}


def test_parse_investor_latest_day_in_eok():
    inv = extras.parse_investor(NAVER)
    assert inv == {"date": "2026-11-28", "foreign": 3210.0, "institution": -2700.0, "individual": -500.0}
    # 구조가 조금 바뀌어 한 단계 더 안에 있어도 찾는다
    assert extras.parse_investor({"result": NAVER})["foreign"] == 3210.0
    assert extras.parse_investor({"x": []}) is None


def test_fetch_investors_falls_back_to_previous():
    def get(url, **kwargs):
        if "KOSPI" in url:
            return FakeResponse(NAVER)
        raise extras.requests.ConnectionError("down")

    prev = {"KQ11": {"investor": {"date": "2026-11-27", "foreign": 1.0, "institution": 2.0, "individual": 3.0}}}
    out = extras.fetch_investors(prev, get=get)
    assert out["KS11"]["foreign"] == 3210.0
    assert out["KQ11"]["foreign"] == 1.0
    assert extras.fetch_investors({}, get=get).keys() == {"KS11"}
