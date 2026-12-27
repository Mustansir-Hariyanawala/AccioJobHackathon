"""One customer turn: understand -> decide. The service then performs the action."""
from datetime import date, datetime, timedelta
from typing import TypedDict

from langgraph.graph import END, START, StateGraph

from app.agent.parser import OPT_OUT, Understanding, parse, parse_address
from app.agent.session import Session
from app.clients import groq
from app.safety.pii import mask
from app.utils.dates import IST, valid_reattempt_dates


class Turn(TypedDict, total=False):
    session: Session
    text: str
    tms: object
    understanding: Understanding
    reply: tuple[str, dict]            # (template key, values)
    action: dict
    end: str                           # "resolve" or "handoff"


def today_ist() -> date:
    return datetime.now(IST).date()


def dates_text() -> str:
    return ", ".join(d.strftime("%a %d %b") for d in valid_reattempt_dates(today_ist()))


def action(name: str, **fields) -> dict:
    base = dict.fromkeys(["deliveryDate", "deliverySlot", "addressLine1", "landmark", "city", "pincode", "rtoReason"])
    return {"action": name, "customerConfirmed": True, **base, **fields}


async def understand(turn: Turn) -> Turn:
    s, text = turn["session"], turn["text"]
    u = parse(text)
    # Address conversations and long digit runs never leave this process.
    local_only = s.reason == "ADDRESS_ISSUE" or sum(c.isdigit() for c in text) >= 5
    if s.reason == "ADDRESS_ISSUE":
        u.address = parse_address(text)
    # Safety intents found by rules are final.
    if not local_only and u.intent not in ("opt_out", "abuse", "money_request"):
        result = await groq.classify(mask(text, (s.name,)), today_ist().strftime("%A %Y-%m-%d"))
        if result:
            u.intent = result["intent"]
            u.slot = result["slot"] or u.slot
            if u.day_offset is None and u.weekday is None:
                u.day_offset = result["day_offset"]
    return {"understanding": u}


def miss(s: Session, reply: tuple[str, dict]) -> Turn:
    s.misses += 1
    if s.misses >= 3:
        return {"reply": ("handoff", {}), "end": "handoff"}
    return {"reply": reply}


def propose(s: Session, proposal: dict, key: str, **values) -> Turn:
    s.pending, s.misses, s.awaiting = proposal, 0, None
    return {"reply": (key, values)}


def reattempt(s: Session, u: Understanding) -> Turn:
    today = today_ist()
    wanted = None
    if u.weekday is not None:
        wanted = today + timedelta(days=(u.weekday - today.weekday()) % 7)
    elif u.day_offset is not None:
        wanted = today + timedelta(days=u.day_offset)
    if wanted:
        if wanted not in valid_reattempt_dates(today):
            s.date, s.pending, s.slot = None, None, u.slot or s.slot
            return miss(s, ("ask_date", {"dates": dates_text()}))
        s.date = wanted.isoformat()
    s.slot = u.slot or s.slot
    if not s.date:
        return {"reply": ("ask_date", {"dates": dates_text()})}
    if not s.slot:
        return {"reply": ("ask_slot", {})}
    shown = date.fromisoformat(s.date).strftime("%a %d %b")
    return propose(s, action("SCHEDULE_REATTEMPT", deliveryDate=s.date, deliverySlot=s.slot),
                   "confirm_reattempt", date=shown, slot=s.slot)


async def address_step(turn: Turn) -> Turn | None:
    s, u, text = turn["session"], turn["understanding"], turn["text"].strip()
    found = dict(u.address)
    # A short answer to "which landmark?" is the landmark itself.
    if s.awaiting == "landmark" and "landmark" not in found and "line1" not in found \
            and u.intent == "other" and 0 < len(text) <= 60 and "?" not in text:
        found["landmark"] = text
    if not found:
        return None
    s.address.update(found)
    s.pending = None
    a = s.address
    pin = a.get("pincode", "")
    if pin:
        ok = len(pin) == 6
        if ok:
            try:
                ok = await turn["tms"].pincode_ok(pin, s.api_key)
            except Exception:
                ok = True              # the backend checks again and fails closed
        if not ok:
            a.pop("pincode")
            s.awaiting = "pincode"
            return miss(s, ("bad_pincode", {}))
    for field_name, key in (("line1", "ask_address"), ("landmark", "ask_landmark"), ("pincode", "bad_pincode")):
        if not a.get(field_name):
            s.awaiting = field_name
            return {"reply": (key, {})}
    return propose(s, action("UPDATE_ADDRESS", addressLine1=a["line1"], landmark=a["landmark"],
                             city=s.city, pincode=a["pincode"]),
                   "confirm_address", city=s.city, **a)


async def decide(turn: Turn) -> Turn:
    s, u = turn["session"], turn["understanding"]
    if u.intent == "abuse":
        return {"reply": ("abusive", {}), "end": "resolve"}
    if u.intent == "money_request":
        s.pending = None
        return miss(s, ("no_promise", {}))

    if s.reason == "ADDRESS_ISSUE":
        result = await address_step(turn)
        if result:
            return result
    if s.pending:
        wants_it = u.affirmed and u.intent == "reattempt" and u.slot is None and u.day_offset is None \
            and s.pending["action"] != "CONFIRM_RTO"
        if u.intent == "yes" or wants_it:
            return {"action": s.pending}
        if u.intent == "no":
            s.pending, s.date, s.slot, s.address = None, None, None, {}
            return miss(s, (f"open_{s.reason}", {"brand": s.brand, "dates": dates_text()}))

    if s.reason == "CUSTOMER_REFUSED":
        proposal = action("CONFIRM_RTO", rtoReason="Customer confirmed refusal of the order")
        if u.intent == "rto":
            return propose(s, proposal, "confirm_rto")
        if u.intent == "yes":          # direct answer to the opening question
            return {"action": proposal}
        if u.intent == "reattempt":    # backend rules do not allow it: a human decides
            return {"reply": ("handoff", {}), "end": "handoff"}
    elif s.reason == "COD_NOT_READY" and u.intent == "prepaid":
        return propose(s, action("SWITCH_TO_PREPAID"), "confirm_prepaid")
    elif u.intent == "rto":
        return {"reply": ("handoff", {}), "end": "handoff"}

    has_time = u.slot or u.day_offset is not None or u.weekday is not None
    if s.reason in ("CUSTOMER_NOT_REACHABLE", "FUTURE_DELIVERY_REQUESTED", "COD_NOT_READY") \
            and (u.intent == "reattempt" or (has_time and u.intent != "other")):
        return reattempt(s, u)
    return miss(s, ("redirect", {}))


builder = StateGraph(Turn)
builder.add_node("understand", understand)
builder.add_node("decide", decide)
builder.add_edge(START, "understand")
builder.add_edge("understand", "decide")
builder.add_edge("decide", END)
graph = builder.compile()


def is_opt_out(text: str) -> bool:
    return bool(OPT_OUT.search(text))
