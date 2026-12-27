from datetime import date

from fastapi import FastAPI
from fastapi.testclient import TestClient

from app.api import eval as eval_api
from app.safety.pii import mask
from app.utils.dates import valid_reattempt_dates


def test_sunday_is_excluded():
    assert valid_reattempt_dates(date(2026, 12, 27)) == [date(2026, 12, d) for d in (28, 29, 30)]


def test_pii_is_masked():
    out = mask("I am Asha Rao, call +91 98765 43210, pin 400001", ("Asha Rao",))
    assert "98765" not in out and "Asha" not in out and "400001" in out


def test_start_returns_contract_shape(monkeypatch):
    saved = []

    async def fake_ndr(awb, key):
        return {"reason_code": "ADDRESS_ISSUE", "customer": {"preferred_language": "hi"}}

    class FakeBackend:
        def __init__(self, key): pass
        async def create_conversation(self, awb, language): return {"id": "c1"}
        async def add_message(self, *args): saved.append(args)
        async def close(self): pass

    monkeypatch.setattr(eval_api.tms, "get_ndr", fake_ndr)
    monkeypatch.setattr(eval_api, "BackendClient", FakeBackend)
    app = FastAPI()
    app.include_router(eval_api.router)
    body = TestClient(app).post("/api/eval/conversations", json={"awb": "A1", "tms_api_key": "k"}).json()
    assert body["conversation_id"] == "c1" and body["messages"][0]["text"]
    assert saved[0][1] == "AI"
