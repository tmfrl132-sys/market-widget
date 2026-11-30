from datetime import datetime
from zoneinfo import ZoneInfo

from collector import build

SEOUL = ZoneInfo("Asia/Seoul")


def kst(y, m, d, hh, mm):
    return datetime(y, m, d, hh, mm, tzinfo=SEOUL)


def test_should_run_weekend_window():
    # 2026-10-31은 토요일
    assert build.should_run(kst(2026, 10, 31, 7, 59)) is True
    assert build.should_run(kst(2026, 10, 31, 8, 0)) is False
    assert build.should_run(kst(2026, 11, 1, 15, 0)) is False
    assert build.should_run(kst(2026, 11, 2, 6, 59)) is False
    assert build.should_run(kst(2026, 11, 2, 7, 0)) is True


def test_should_run_converts_utc_to_seoul():
    # UTC 금 23:00 = 서울 토 08:00
    assert build.should_run(datetime(2026, 10, 30, 23, 0, tzinfo=ZoneInfo("UTC"))) is False


def fake_quotes(prev):
    return [{"id": f"Q{i}", "name": "x", "price": 1.0, "change": 0.0, "change_pct": 0.0,
             "history": [1.0], "stale": False} for i in range(10)]


def test_build_data_shape():
    seen = {}

    def quotes(prev):
        seen["prev"] = prev
        return fake_quotes(prev)

    prev = {"quotes": [{"id": "KS11", "price": 1.0}], "events": []}
    data = build.build_data(kst(2026, 10, 30, 10, 30), prev,
                            fetch_quotes=quotes, fetch_events=lambda today: [],
                            fetch_fear_greed=lambda prev: None, fetch_investors=lambda prev: {})
    assert data["updated_at"] == "2026-10-30T10:30:00+09:00"
    assert len(data["quotes"]) == 10
    assert data["events"] == []
    assert seen["prev"] == {"KS11": {"id": "KS11", "price": 1.0}}


def test_build_without_previous():
    data = build.build_data(kst(2026, 10, 30, 10, 30), None,
                            fetch_quotes=fake_quotes, fetch_events=lambda today: [],
                            fetch_fear_greed=lambda prev: None, fetch_investors=lambda prev: {})
    assert len(data["quotes"]) == 10


def test_build_adds_investor_and_fear_greed():
    def quotes(prev):
        return [{"id": "KS11", "price": 1.0}, {"id": "GSPC", "price": 2.0}]

    fg = {"score": 55.0, "rating": "greed", "previous_close": 50.0, "history": [50.0, 55.0], "dates": ["2026-10-29", "2026-10-30"]}
    data = build.build_data(kst(2026, 10, 30, 10, 30), None, fetch_quotes=quotes, fetch_events=lambda today: [],
                            fetch_fear_greed=lambda prev: fg,
                            fetch_investors=lambda prev: {"KS11": {"date": "2026-10-30", "foreign": -100.0, "institution": 50.0, "individual": 40.0}})
    assert data["fear_greed"] == fg
    assert data["quotes"][0]["investor"]["foreign"] == -100.0
    assert "investor" not in data["quotes"][1]
    nofg = build.build_data(kst(2026, 10, 30, 10, 30), None, fetch_quotes=quotes, fetch_events=lambda today: [],
                            fetch_fear_greed=lambda prev: None, fetch_investors=lambda prev: {})
    assert "fear_greed" not in nofg
