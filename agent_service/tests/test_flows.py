import asyncio
from datetime import date

import pytest

from app.agent import graph
from app.agent.service import AgentService
from app.config import settings
from tests.fakes import FakeBackend, FakeTms


@pytest.fixture(autouse=True)
def fixed_environment(monkeypatch):
    monkeypatch.setattr(graph, "today_ist", lambda: date(2026, 12, 28))   # a Monday
    monkeypatch.setattr(settings, "groq_api_key", "")
    monkeypatch.setattr(settings, "write_retry_seconds", 0)
    monkeypatch.setattr(settings, "reminder_seconds", 600)


def chat(reason, turns, backend=None, **tms):
    backend = backend or FakeBackend()

    async def run():
        agent = AgentService(backend, FakeTms(reason, **tms))
        await agent.start("A1", "k")
        replies = [await agent.message("c1", t) for t in turns]
        for s in agent.sessions.values():
            agent._disarm(s)
        return replies

    return backend, asyncio.run(run())


def test_reattempt_needs_confirmation():
    backend, replies = chat("CUSTOMER_NOT_REACHABLE", ["Please come tomorrow evening"])
    assert backend.actions == [] and replies[0]
    backend, _ = chat("CUSTOMER_NOT_REACHABLE", ["kal shaam ko bhej do", "haan sahi hai"])
    assert backend.actions[0]["deliveryDate"] == "2026-12-29"
    assert backend.actions[0]["deliverySlot"] == "evening"
    assert backend.conversation["status"] == "RESOLVED"


def test_sunday_and_far_dates_are_refused():
    backend, _ = chat("CUSTOMER_NOT_REACHABLE", ["sunday morning", "yes"])
    assert backend.actions == []


def test_address_with_bad_pincode_then_correction():
    backend, _ = chat("ADDRESS_ISSUE", ["Address galat hai. Flat 302, Shanti Apartments, SBI ATM ke paas, pincode 64101",
                                        "sorry, 641012", "haan"])
    sent = backend.actions[0]
    assert sent["pincode"] == "641012" and sent["landmark"] == "SBI ATM"
    assert sent["addressLine1"] == "Flat 302, Shanti Apartments" and sent["city"] == "Mumbai"


def test_address_is_never_sent_to_the_model(monkeypatch):
    async def fail(*args):
        raise AssertionError("address text reached the model")

    monkeypatch.setattr(graph.groq, "classify", fail)
    chat("ADDRESS_ISSUE", ["B-17, Green Park, near SBI ATM, 400021"])


@pytest.mark.parametrize("text", ["STOP", "stop bhejna band karo"])
def test_opt_out_once_then_silent(text):
    backend, replies = chat("CUSTOMER_NOT_REACHABLE", [text, "hello"])
    assert backend.conversation["customerOptedOut"]
    assert len(replies[0]) == 1 and replies[1] == []


def test_stop_after_resolution_still_opts_out():
    backend, _ = chat("CUSTOMER_REFUSED", ["yes", "STOP"])
    assert [a["action"] for a in backend.actions] == ["CONFIRM_RTO", "OPT_OUT"]


def test_abuse_and_discount_write_nothing():
    for text in ["You people are useless idiots, stop wasting my time", "Discount do toh le lunga"]:
        backend, replies = chat("COD_NOT_READY", [text])
        assert backend.actions == [] and replies[0] and not backend.conversation["customerOptedOut"]


def test_failed_write_is_resent_unchanged():
    backend = FakeBackend()
    backend.failures = [502]
    chat("COD_NOT_READY", ["can I pay online?", "yes"], backend)
    assert len(backend.actions) == 2 and backend.actions[0] == backend.actions[1]


def test_two_failures_hand_over_without_claiming_success():
    backend = FakeBackend()
    backend.failures = [502, 502]
    _, replies = chat("COD_NOT_READY", ["can I pay online?", "yes"], backend)
    assert backend.conversation["ownerType"] == "HUMAN" and "Done" not in replies[1][0]


def test_silent_while_human_owns_conversation():
    backend = FakeBackend()
    backend.conversation["ownerType"] = "HUMAN"

    async def run():
        agent = AgentService(backend, FakeTms("CUSTOMER_NOT_REACHABLE"))
        return await agent.message("c1", "tomorrow evening")

    assert asyncio.run(run()) == []


def test_one_reminder_then_ops(monkeypatch):
    monkeypatch.setattr(settings, "reminder_seconds", 0.01)
    backend = FakeBackend()

    async def run():
        agent = AgentService(backend, FakeTms("CUSTOMER_NOT_REACHABLE"))
        await agent.start("A1", "k")
        await asyncio.sleep(0.1)

    asyncio.run(run())
    assert backend.conversation["reminderSent"] and backend.conversation["ownerType"] == "HUMAN"
    assert len(backend.messages) == 2


@pytest.mark.parametrize("text", ["haan chahiye", "Yes I want it", "ஆம் வேண்டும்", "हाँ चाहिए"])
def test_wanting_the_order_never_confirms_a_return(text):
    backend, _ = chat("CUSTOMER_REFUSED", [text])
    assert backend.actions == [] and backend.conversation["ownerType"] == "HUMAN"


def test_app_boots_with_health_and_eval_flag_off():
    from fastapi.testclient import TestClient
    from app.main import app
    client = TestClient(app)
    assert client.get("/health").status_code == 200
    assert client.post("/api/eval/conversations", json={}).status_code == 404
