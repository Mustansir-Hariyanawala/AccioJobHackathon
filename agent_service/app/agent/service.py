"""Connects the graph to the backend. All state changes happen through Spring."""
import asyncio
import logging
from datetime import date

import httpx

from app.agent import graph as agent_graph
from app.agent.parser import detect_language
from app.agent.session import Session
from app.agent.templates import T, render
from app.config import settings

log = logging.getLogger("agent")


class AgentError(Exception):
    def __init__(self, status: int, detail: str):
        super().__init__(detail)
        self.status, self.detail = status, detail


def status_of(error: Exception) -> int | None:
    return error.response.status_code if isinstance(error, httpx.HTTPStatusError) else None


class AgentService:
    def __init__(self, backend, tms):
        self.backend, self.tms = backend, tms
        self.sessions: dict[str, Session] = {}

    # ---- start ----
    async def start(self, awb: str, api_key: str) -> dict:
        ndr = await self.tms.get_ndr(awb, api_key)
        reason = (ndr or {}).get("reason_code")
        if f"open_{reason}" not in T:
            raise AgentError(404, "No supported NDR for this AWB")
        customer = ndr.get("customer") or {}
        language = customer.get("preferred_language") or "en"
        conversation = await self._create(awb, language)
        cid = conversation["id"]
        s = self.sessions.get(cid) or self._session(cid, awb, api_key, ndr, language)
        self.sessions[cid] = s
        async with s.lock:
            existing = [m for m in await self.backend.get_messages(cid) if m["sender"] == "AI"]
            if existing:               # already started: do not send a second opening
                return {"conversation_id": cid, "messages": [{"text": existing[-1]["content"]}]}
            text = render(f"open_{reason}", language, brand=s.brand, dates=agent_graph.dates_text())
            await self.backend.add_message(cid, "AI", text, language)
            self._arm(s)
        return {"conversation_id": cid, "messages": [{"text": text}]}

    async def _create(self, awb: str, language: str) -> dict:
        try:
            return await self.backend.create_conversation(awb, language)
        except httpx.HTTPStatusError as error:
            if status_of(error) == 409:
                raise AgentError(409, "Customer has opted out") from error
            if status_of(error) != 404:
                raise
        # Not imported yet. The backend can only sync everything, not one AWB.
        try:
            await self.backend.sync_open_ndrs()
        except httpx.HTTPError as error:
            log.warning("NDR sync failed: %s", type(error).__name__)
        try:
            return await self.backend.create_conversation(awb, language)
        except httpx.HTTPStatusError as error:
            raise AgentError(404, "Shipment is not in the backend yet. Sync NDRs and try again.") from error

    def _session(self, cid, awb, api_key, ndr, language) -> Session:
        return Session(cid, awb, ndr["reason_code"], api_key, language=language,
                       city=(ndr.get("address") or {}).get("city") or "",
                       brand=ndr.get("brand") or "",
                       name=(ndr.get("customer") or {}).get("name") or "")

    async def _recover(self, cid: str) -> Session:
        """Rebuild after a restart. Partial answers are lost; the customer is asked again."""
        try:
            conversation = await self.backend.get_conversation(cid)
        except httpx.HTTPStatusError as error:
            raise AgentError(404, "Unknown conversation") from error
        ndr = await self.tms.get_ndr(conversation["awb"], settings.tms_api_key)
        if not ndr:
            raise AgentError(404, "No NDR for this conversation")
        session = self._session(cid, conversation["awb"], settings.tms_api_key, ndr,
                                conversation.get("language") or "en")
        return self.sessions.setdefault(cid, session)

    # ---- one customer turn ----
    async def message(self, cid: str, text: str) -> list[str]:
        s = self.sessions.get(cid) or await self._recover(cid)
        text = text.strip()
        if not text:
            return []
        async with s.lock:
            self._disarm(s)
            conversation = await self.backend.get_conversation(cid)
            s.language = detect_language(text, s.language)
            active = conversation["status"] == "ACTIVE"
            if conversation["customerOptedOut"]:
                return []
            if agent_graph.is_opt_out(text):
                return await self._opt_out(s, text, active)
            if not active:
                return []
            await self.backend.add_message(cid, "CUSTOMER", text, s.language)
            if conversation["ownerType"] == "HUMAN":
                return []
            turn = await agent_graph.graph.ainvoke({"session": s, "text": text, "tms": self.tms})
            if turn["understanding"].intent == "opt_out":     # found by the model
                return await self._opt_out(s, None, True)
            if turn.get("action"):
                replies = await self._execute(s, turn["action"])
            else:
                key, values = turn["reply"]
                replies = [await self._say(s, key, **values)]
                await self._finish(s, turn.get("end"))
                if not turn.get("end"):
                    self._arm(s)
            return [r for r in replies if r]

    async def _opt_out(self, s: Session, text: str | None, active: bool) -> list[str]:
        if active:
            # The backend only recognises the exact word STOP; it saves it locally first.
            if text and text.upper() != "STOP":
                await self.backend.add_message(s.conversation_id, "CUSTOMER", text, s.language)
            await self.backend.add_message(s.conversation_id, "CUSTOMER", "STOP", s.language)
        else:
            try:
                await self.backend.execute_action(s.awb, agent_graph.action("OPT_OUT"))
            except httpx.HTTPError as error:
                log.error("Opt-out failed for conversation %s: %s", s.conversation_id, type(error).__name__)
                return [render("handoff", s.language)]
        s.pending = None
        # One confirmation, not stored: the backend blocks messages after opt-out.
        return [render("optout", s.language)]

    async def _execute(self, s: Session, proposal: dict) -> list[str | None]:
        """Submits exactly what the customer confirmed, so the idempotency key is stable."""
        for attempt in (1, 2):
            try:
                result = await self.backend.execute_action(s.awb, proposal)
                if result.get("status") == "SUCCEEDED":
                    values = {}
                    if proposal["action"] == "SCHEDULE_REATTEMPT":
                        values = {"date": date.fromisoformat(proposal["deliveryDate"]).strftime("%a %d %b"),
                                  "slot": proposal["deliverySlot"]}
                    key = {"SCHEDULE_REATTEMPT": "done_reattempt", "SWITCH_TO_PREPAID": "done_prepaid",
                           "UPDATE_ADDRESS": "done_address", "CONFIRM_RTO": "done_rto"}[proposal["action"]]
                    reply = await self._say(s, key, **values)
                    await self._finish(s, "resolve")
                    return [reply]
                break
            except httpx.HTTPError as error:
                status = status_of(error)
                log.warning("Write failed: conversation=%s action=%s status=%s attempt=%s",
                            s.conversation_id, proposal["action"], status, attempt)
                if status == 422 and proposal["action"] == "UPDATE_ADDRESS":
                    s.pending, s.awaiting = None, "pincode"
                    s.address.pop("pincode", None)
                    self._arm(s)
                    return [await self._say(s, "bad_pincode")]
                if status in (400, 404, 422) or attempt == 2:
                    break
                # 409, 502 or timeout: outcome unknown. Wait, then resend the same request.
                await asyncio.sleep(settings.write_retry_seconds)
        s.pending = None
        reply = await self._say(s, "handoff")
        await self._finish(s, "handoff")
        return [reply]

    async def _say(self, s: Session, key: str, **values) -> str | None:
        text = render(key, s.language, **values)
        try:
            await self.backend.add_message(s.conversation_id, "AI", text, s.language)
        except httpx.HTTPStatusError as error:
            if status_of(error) == 409:        # human took over, resolved or opted out
                return None
            raise
        return text

    async def _finish(self, s: Session, end: str | None) -> None:
        if not end:
            return
        try:
            if end == "resolve":
                await self.backend.resolve(s.conversation_id)
            else:
                await self.backend.takeover(s.conversation_id)
        except httpx.HTTPError as error:
            log.warning("Could not %s conversation %s: %s", end, s.conversation_id, type(error).__name__)

    # ---- one reminder, then hand to ops ----
    def _arm(self, s: Session) -> None:
        self._disarm(s)
        s.timer = asyncio.create_task(self._follow_up(s))

    def _disarm(self, s: Session) -> None:
        if s.timer and not s.timer.done():
            s.timer.cancel()
        s.timer = None

    async def _follow_up(self, s: Session) -> None:
        await asyncio.sleep(settings.reminder_seconds)
        try:
            conversation = await self.backend.get_conversation(s.conversation_id)
            if conversation["status"] != "ACTIVE" or conversation["ownerType"] != "AI":
                return
            if not conversation["reminderSent"]:
                await self.backend.send_reminder(s.conversation_id, render("reminder", s.language), s.language)
                await asyncio.sleep(settings.reminder_seconds)
            await self.backend.takeover(s.conversation_id)
        except httpx.HTTPError as error:
            log.warning("Follow-up failed for conversation %s: %s", s.conversation_id, type(error).__name__)
