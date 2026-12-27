"""Chat endpoints for the web UI, and the eval hooks required by the brief."""
from fastapi import APIRouter, HTTPException, Request
from pydantic import BaseModel, Field

from app.agent.service import AgentError
from app.config import settings


class StartRequest(BaseModel):
    awb: str


class EvalStartRequest(StartRequest):
    tms_api_key: str


class CustomerMessage(BaseModel):
    text: str = Field(max_length=1000)


async def _start(request: Request, awb: str, api_key: str):
    try:
        return await request.app.state.agent.start(awb, api_key)
    except AgentError as error:
        raise HTTPException(error.status, error.detail) from error


async def _message(request: Request, conversation_id: str, text: str):
    try:
        replies = await request.app.state.agent.message(conversation_id, text)
    except AgentError as error:
        raise HTTPException(error.status, error.detail) from error
    return {"messages": [{"text": reply} for reply in replies]}


chat_router = APIRouter(prefix="/api/agent/conversations", tags=["chat"])
eval_router = APIRouter(prefix="/api/eval/conversations", tags=["eval"])


@chat_router.post("")
async def start(body: StartRequest, request: Request):
    return await _start(request, body.awb, settings.tms_api_key)


@eval_router.post("")
async def eval_start(body: EvalStartRequest, request: Request):
    # The backend writes with its own key, so another tenant's shipments cannot be served.
    if settings.tms_api_key and body.tms_api_key != settings.tms_api_key:
        raise HTTPException(409, "tms_api_key differs from the key this deployment is bound to")
    return await _start(request, body.awb, body.tms_api_key)


@chat_router.post("/{conversation_id}/messages")
@eval_router.post("/{conversation_id}/messages")
async def message(conversation_id: str, body: CustomerMessage, request: Request):
    return await _message(request, conversation_id, body.text)
