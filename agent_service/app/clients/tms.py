"""READ ONLY access to the TMS (NDR context, pincode check). Add no write methods here."""
import asyncio

import httpx

from app.config import settings


class TmsReader:
    def __init__(self, transport: httpx.AsyncBaseTransport | None = None):
        self._http = httpx.AsyncClient(base_url=settings.tms_base_url, timeout=12, transport=transport)

    async def _get(self, path: str, api_key: str, **params) -> dict:
        for attempt in range(4):
            try:
                response = await self._http.get(path, params=params or None,
                                                headers={"Authorization": f"Bearer {api_key}"})
            except httpx.TransportError:
                if attempt == 3:
                    raise
                await asyncio.sleep(2 ** attempt)
                continue
            if (response.status_code == 429 or response.status_code >= 500) and attempt < 3:
                retry_after = response.headers.get("Retry-After", "")
                await asyncio.sleep(int(retry_after) if retry_after.isdigit() else 2 ** attempt)
                continue
            response.raise_for_status()
            return response.json()

    async def get_ndr(self, awb: str, api_key: str) -> dict | None:
        body = await self._get("/v1/ndr", api_key, awb=awb)
        # Accept a page ({"data": [...]}) or a single record.
        records = body.get("data", body) if isinstance(body, dict) else body
        if isinstance(records, list):
            return max(records, key=lambda r: r.get("attempt_no", 0), default=None)
        return records

    async def pincode_ok(self, pincode: str, api_key: str) -> bool:
        body = await self._get(f"/v1/pincodes/{pincode}", api_key)
        return bool(body.get("valid")) and bool(body.get("serviceable"))
