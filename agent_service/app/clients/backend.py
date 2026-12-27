"""Spring Boot client. The only path the agent uses to change anything."""
import httpx

from app.config import settings


class BackendClient:
    def __init__(self, transport: httpx.AsyncBaseTransport | None = None):
        self._http = httpx.AsyncClient(base_url=settings.backend_base_url,
                                       timeout=settings.backend_timeout_seconds, transport=transport)

    async def _call(self, method: str, path: str, **kwargs):
        response = await self._http.request(method, path, **kwargs)
        response.raise_for_status()
        return response.json() if response.content else None

    async def create_conversation(self, awb: str, language: str) -> dict:
        return await self._call("POST", "/api/v1/conversations", json={"awb": awb, "language": language})

    async def get_conversation(self, cid: str) -> dict:
        return await self._call("GET", f"/api/v1/conversations/{cid}")

    async def get_messages(self, cid: str) -> list[dict]:
        return await self._call("GET", f"/api/v1/conversations/{cid}/messages")

    async def add_message(self, cid: str, sender: str, content: str, language: str) -> dict:
        return await self._call("POST", f"/api/v1/conversations/{cid}/messages",
                                json={"sender": sender, "content": content, "language": language})

    async def send_reminder(self, cid: str, content: str, language: str) -> dict:
        return await self._call("POST", f"/api/v1/conversations/{cid}/reminder",
                                json={"sender": "AI", "content": content, "language": language})

    async def takeover(self, cid: str) -> dict:
        return await self._call("POST", f"/api/v1/conversations/{cid}/takeover")

    async def resolve(self, cid: str) -> dict:
        return await self._call("POST", f"/api/v1/conversations/{cid}/resolve")

    async def execute_action(self, awb: str, action: dict) -> dict:
        return await self._call("POST", f"/api/v1/shipments/{awb}/actions", json=action)

    async def sync_open_ndrs(self) -> None:
        await self._call("POST", "/api/v1/ndrs/sync", params={"status": "open"},
                         timeout=settings.sync_timeout_seconds)
