"""Test hooks. Paths and shapes come from the brief: do not change them."""
from fastapi import APIRouter, HTTPException
from pydantic import BaseModel

from app.agent.templates import OPENING
from app.clients import tms
from app.clients.backend import BackendClient
from app.utils.dates import valid_reattempt_dates

router = APIRouter(prefix="/api/eval/conversations")

# In memory: one agent instance only. Never log api_key.
SESSIONS: dict[str, dict] = {}


class StartRequest(BaseModel):
    awb: str
    tms_api_key: str


class CustomerMessage(BaseModel):
    text: str


@router.post("")
async def start(request: StartRequest):
    ndr = await tms.get_ndr(request.awb, request.tms_api_key)
    if not ndr or ndr.get("reason_code") not in OPENING:
        raise HTTPException(404, "No supported NDR for this AWB")
    language = (ndr.get("customer") or {}).get("preferred_language") or "en"
    backend = BackendClient(request.tms_api_key)
    try:
        conversation = await backend.create_conversation(request.awb, language)
        dates = ", ".join(d.strftime("%a %d %b") for d in valid_reattempt_dates())
        # TODO (minute 25-40): pick the template for `language`.
        text = OPENING[ndr["reason_code"]].format(dates=dates)
        await backend.add_message(conversation["id"], "AI", text, "en")
    finally:
        await backend.close()
    SESSIONS[conversation["id"]] = {"awb": request.awb, "api_key": request.tms_api_key,
                                    "ndr": ndr, "language": language, "pending_action": None}
    return {"conversation_id": conversation["id"], "messages": [{"text": text}]}


@router.post("/{conversation_id}/messages")
async def message(conversation_id: str, body: CustomerMessage):
    if conversation_id not in SESSIONS:
        raise HTTPException(404, "Unknown conversation")
    # TODO (minute 25-40): run the LangGraph turn here.
    raise HTTPException(501, "Agent turn not built yet")
