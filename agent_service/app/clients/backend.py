"""The only path the agent uses to change anything. Never writes to the TMS or DB."""
import httpx

from app.config import settings


class BackendClient:
    def __init__(self, tms_api_key: str | None = None, transport: httpx.AsyncBaseTransport | None = None):
        headers = {"X-TMS-Api-Key": tms_api_key} if tms_api_key else {}
        self._http = httpx.AsyncClient(
            base_url=settings.backend_base_url,
            headers=headers,
            timeout=settings.backend_timeout_seconds,
            transport=transport,
        )

    async def _call(self, method: str, path: str, json: dict | None = None):
        response = await self._http.request(method, path, json=json)
        response.raise_for_status()
        return response.json() if response.content else None

    async def create_conversation(self, awb: str, language: str) -> dict:
        return await self._call("POST", "/api/v1/conversations", {"awb": awb, "language": language})

    async def get_conversation(self, conversation_id: str) -> dict:
        return await self._call("GET", f"/api/v1/conversations/{conversation_id}")

    async def add_message(self, conversation_id: str, sender: str, content: str, language: str) -> dict:
        return await self._call("POST", f"/api/v1/conversations/{conversation_id}/messages",
                                {"sender": sender, "content": content, "language": language})

    async def send_reminder(self, conversation_id: str, content: str, language: str) -> dict:
        return await self._call("POST", f"/api/v1/conversations/{conversation_id}/reminder",
                                {"sender": "AI", "content": content, "language": language})

    async def execute_action(self, awb: str, action: dict) -> dict:
        return await self._call("POST", f"/api/v1/shipments/{awb}/actions", action)

    async def close(self):
        await self._http.aclose()
