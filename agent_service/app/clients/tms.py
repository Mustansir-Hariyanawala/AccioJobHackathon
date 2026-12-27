"""READ ONLY access to the TMS, used to get NDR context. Add no write methods here."""
import asyncio

import httpx

from app.config import settings


async def get_ndr(awb: str, api_key: str, transport: httpx.AsyncBaseTransport | None = None) -> dict | None:
    async with httpx.AsyncClient(base_url=settings.tms_base_url, timeout=12, transport=transport) as http:
        for attempt in range(4):
            try:
                response = await http.get("/v1/ndr", params={"awb": awb},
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
            body = response.json()
            # Shape for ?awb= is not confirmed: accept a page or a single record.
            records = body.get("data", body) if isinstance(body, dict) else body
            if isinstance(records, list):
                return max(records, key=lambda r: r.get("attempt_no", 0), default=None)
            return records
