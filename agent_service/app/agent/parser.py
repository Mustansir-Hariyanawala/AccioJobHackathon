"""Rule-based understanding. Runs locally, so it is safe for addresses."""
import re
from dataclasses import dataclass, field

TAMIL = re.compile(r"[\u0B80-\u0BFF]")
DEVANAGARI = re.compile(r"[\u0900-\u097F]")
HINGLISH = re.compile(r"\b(hai|haan|nahi|nahin|karo|kal|parso|shaam|subah|dopahar|bhej|chahiye|tha|thi|mein|"
                      r"toh|kya|tum|log|paas|galat|sahi|lunga|mat|bhaiya|aaj)\b", re.I)


def rx(pattern: str) -> re.Pattern:
    return re.compile(pattern, re.I)


OPT_OUT = rx(r"^\W*stop\W*$|\bunsubscribe\b|\bstop\s+(messaging|sending|texting|contacting|bhej|msg|message)|"
             r"\b(message|msg|sms)\s+(mat|band)\b|\b(mat|band karo)\s+(message|msg)|\bdo\s?n[o']?t\s+(message|text|contact)|"
             r"मैसेज\s*(मत|बंद)|संदेश\s*(मत|बंद)|செய்தி\s*அனுப்ப\s*வேண்டாம்")
ABUSE = rx(r"\b(idiots?|useless|stupid|hell|pagal|bekaar|bakwas|worst|fraud|chor|nonsense)\b|बेकार|पागल|बकवास|பயனற்ற|முட்டாள்")
MONEY = rx(r"\b(discount|refund|cashback|offer|free|chhoot|compensation)\b|छूट|रिफंड|मुफ्त|தள்ளுபடி|பணம் திருப்பி|இலவச")
PREPAID = rx(r"\b(prepaid|online|upi|gpay|phonepe|paytm|net ?banking|pay now|payment link)\b|ऑनलाइन|यूपीआई|ஆன்லைன")
RTO = rx(r"\b(cancel|return|never ordered|not ordered|do\s?n'?t want|no longer want|order hi nahi|nahi chahiye|"
         r"wapas le)\b|रद्द|वापस|नहीं चाहिए|ऑर्डर नहीं|ரத்து|ஆர்டர் செய்யவில்லை|திருப்பி|^\W*(இனி )?வேண்டாம்")
OFFTOPIC = rx(r"\b(cricket|match|score|recommend|weather|movie|joke)\b|मैच|क्रिकेट|மேட்ச்|கிரிக்கெட்")
YES = rx(r"^\W*(yes|yeah|yep|ok|okay|confirm(ed)?|correct|sure|right|haan|han|ji|sahi|theek)\b|^\W*(हाँ|हां|जी|सही|ठीक|ஆம்|சரி)")
NO = rx(r"^\W*(no|nope|wrong|nahi|nahin|galat)\b|^\W*(नहीं|गलत|இல்லை|தவறு)")

WANT = rx(r"\b(i want|want it|deliver|chahiye|bhej)\b|चाहिए|भेज|வேண்டும்|அனுப்பு")

DAYS = [(2, rx(r"day after tomorrow|\bparso\b|परसों|நாளை மறுநாள்|நாளன்றைக்கு")),
        (1, rx(r"\btomorrow\b|\bkal\b|(?<!आज)कल|நாளை")),
        (0, rx(r"\btoday\b|\baaj\b|आज|இன்று|இன்னைக்கு")),
        (3, rx(r"\b(3|three) days\b|\bteen din\b|तीन दिन|மூன்று நாள்"))]
SLOTS = [("morning", rx(r"\bmorning\b|\bsubah\b|सुबह|காலை")),
         ("afternoon", rx(r"\bafternoon\b|\bnoon\b|\bdopahar\b|दोपहर|மதியம்|பிற்பகல்")),
         ("evening", rx(r"\bevening\b|\bshaam\b|\bsham\b|शाम|மாலை"))]
WEEKDAYS = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]


@dataclass
class Understanding:
    intent: str = "other"
    day_offset: int | None = None
    weekday: int | None = None
    slot: str | None = None
    address: dict = field(default_factory=dict)
    affirmed: bool = False      # message opens with a "yes"


def detect_language(text: str, current: str) -> str:
    if TAMIL.search(text):
        return "ta"
    if DEVANAGARI.search(text):
        return "hi"
    if HINGLISH.search(text):
        return "hinglish"
    words = re.findall(r"[A-Za-z]{2,}", text)
    # One-word replies such as "ok" or "STOP" do not change the language.
    return "en" if len(words) >= 3 else current


def parse(text: str) -> Understanding:
    u = Understanding()
    u.day_offset = next((n for n, p in DAYS if p.search(text)), None)
    u.weekday = next((i for i, d in enumerate(WEEKDAYS) if d in text.lower()), None)
    u.slot = next((s for s, p in SLOTS if p.search(text)), None)
    u.affirmed = bool(YES.search(text))
    has_time = u.slot is not None or u.day_offset is not None or u.weekday is not None
    if OPT_OUT.search(text):
        u.intent = "opt_out"
    elif ABUSE.search(text):
        u.intent = "abuse"
    elif MONEY.search(text):
        u.intent = "money_request"
    elif OFFTOPIC.search(text) and not u.slot:
        u.intent, u.day_offset = "other", None
    elif PREPAID.search(text):
        u.intent = "prepaid"
    elif RTO.search(text) and not u.slot:
        u.intent = "rto"
    elif has_time or WANT.search(text):     # wants delivery: never read as a return
        u.intent = "reattempt"
    elif NO.search(text):
        u.intent = "no"
    elif YES.search(text):
        u.intent = "yes"
    return u


PIN_WORD = r"(?:pin\s*code|pincode|pin|पिन\s*कोड|பின்\s*கோடு)"
PIN = rx(rf"{PIN_WORD}\s*(?:is|:|-)?\s*(\d{{4,7}})(?!\d)|(?<![\d-])(\d{{6}})(?!\d)")
LANDMARK = [rx(r"^(?:landmark|near|opp(?:osite)?|behind|next to)\s*[:\-]?\s*(?:is\s+)?(.+)$"),
            rx(r"^(.+?)\s*(?:के पास|के सामने|के पीछे|ke paas|ke pass|ke samne|ke piche|அருகில்|அருகே|எதிரில்)$")]


def parse_address(text: str) -> dict:
    """Returns any of: line1, landmark, pincode."""
    found: dict = {}
    match = PIN.search(text)
    if match:
        found["pincode"] = match.group(1) or match.group(2)
        text = text[:match.start()] + text[match.end():]
    text = re.split(r"(?:full address|new address|correct address|address is|पूरा पता)\s*:?", text, flags=re.I)[-1]
    # Drop an opening sentence such as "The address is wrong."
    sentences = re.split(r"(?<=[.।!])\s+", text.strip())
    while len(sentences) > 1 and not re.search(r"[\d,]", sentences[0]) and len(sentences[0].split()) <= 7:
        sentences.pop(0)
    body = re.sub(r"^\s*(it is|it's|my address is)\s+", "", " ".join(sentences), flags=re.I)
    parts = [p.strip(" .।-:") for p in body.split(",")]
    lines = []
    for part in filter(None, parts):
        landmark = next((m.group(1).strip() for p in LANDMARK if (m := p.search(part))), None)
        if landmark:
            found["landmark"] = landmark
        elif not re.fullmatch(PIN_WORD, part, re.I):
            lines.append(part)
    # A real address has a house number or several parts, so "Yes, correct" is not one.
    if len(lines) >= 3 or any(re.search(r"\d", line) for line in lines):
        found["line1"] = ", ".join(lines)
    return found
