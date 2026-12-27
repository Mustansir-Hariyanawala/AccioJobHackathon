import asyncio
from dataclasses import dataclass, field


@dataclass
class Session:
    conversation_id: str
    awb: str
    reason: str
    api_key: str
    language: str = "en"
    city: str = ""
    brand: str = ""
    name: str = ""                     # only used to mask it out of model input
    pending: dict | None = None        # exact action awaiting "yes"
    date: str | None = None
    slot: str | None = None
    address: dict = field(default_factory=dict)
    awaiting: str | None = None
    misses: int = 0
    lock: asyncio.Lock = field(default_factory=asyncio.Lock)
    timer: asyncio.Task | None = None
