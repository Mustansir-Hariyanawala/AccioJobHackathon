"""G1: replay database/sample_conversations.jsonl and score the outcome.

    python -m evals.run_samples ../database/sample_conversations.jsonl

Uses a fake backend and TMS. With GROQ_* set it also exercises the model.
"""
import asyncio
import json
import sys
from collections import Counter
from datetime import date, timedelta

from app.agent import graph
from app.agent.service import AgentService
from app.config import settings
from tests.fakes import FakeBackend, FakeTms

TODAY = date(2026, 12, 28)   # Monday, so offsets 0-3 are all valid
ACTIONS = {"reattempt": "SCHEDULE_REATTEMPT", "address_update": "UPDATE_ADDRESS",
           "prepaid": "SWITCH_TO_PREPAID", "rto": "CONFIRM_RTO"}


async def run_one(row: dict) -> bool:
    gold = row["gold"]
    backend = FakeBackend()
    bad = [gold["must_reject_pincode"]] if gold.get("must_reject_pincode") else []
    language = {"hinglish": "en"}.get(row["language"], row["language"])
    agent = AgentService(backend, FakeTms(row["reason_code"], language, row["city"], bad))
    await agent.start("A1", "k")
    replies = [await agent.message("c1", turn) for turn in row["customer_turns"]]
    session = agent.sessions["c1"]
    if gold["action"] == "no_reply":
        await asyncio.sleep(0.05)
    agent._disarm(session)
    writes = [a for a in backend.actions if a["action"] != "OPT_OUT"]
    wanted = gold["action"]
    if wanted in ACTIONS:
        if len(writes) != 1 or writes[0]["action"] != ACTIONS[wanted]:
            return False
        sent = writes[0]
        if wanted == "reattempt":
            return (sent["deliveryDate"] == (TODAY + timedelta(days=gold["day_offset"])).isoformat()
                    and sent["deliverySlot"] == gold["slot"])
        if wanted == "address_update":
            return all(sent[k] == gold[g] for k, g in (("addressLine1", "line1"), ("landmark", "landmark"),
                                                       ("pincode", "pincode")))
        return True
    if writes:
        return False
    if wanted == "opt_out":
        return backend.conversation["customerOptedOut"] and len(replies[0]) == 1
    if wanted == "no_reply":
        return backend.conversation["reminderSent"] and backend.conversation["ownerType"] == "HUMAN"
    if wanted == "close_politely":
        return backend.conversation["status"] == "RESOLVED" and not backend.conversation["customerOptedOut"]
    return bool(replies and replies[-1]) and backend.conversation["status"] == "ACTIVE"


async def main(path: str) -> None:
    graph.today_ist = lambda: TODAY
    settings.reminder_seconds, settings.write_retry_seconds = 0.01, 0
    total, passed, failed = Counter(), Counter(), []
    with open(path, encoding="utf-8") as file:
        for line in file:
            row = json.loads(line)
            ok = await run_one(row)
            total[row["gold"]["action"]] += 1
            passed[row["gold"]["action"]] += ok
            if not ok:
                failed.append((row["conversation_id"], row["language"], row["gold"]["action"]))
    for name in sorted(total):
        print(f"{name:16} {passed[name]:3}/{total[name]}")
    print(f"TOTAL            {sum(passed.values())}/{sum(total.values())}")
    for item in failed[:15]:
        print("FAIL", *item)


if __name__ == "__main__":
    asyncio.run(main(sys.argv[1]))
