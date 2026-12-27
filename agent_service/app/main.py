import logging

import httpx
from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from app.agent.service import AgentService
from app.api import chat, health
from app.clients.backend import BackendClient
from app.clients.tms import TmsReader
from app.config import settings

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
logging.getLogger("httpx").setLevel(logging.WARNING)   # its INFO lines include AWBs and pincodes

app = FastAPI(title="Dellivery NDR agent")
app.state.agent = AgentService(BackendClient(), TmsReader())
allowed_origins = [o.strip().rstrip("/") for o in settings.cors_allowed_origins.split(",") if o.strip()]
app.add_middleware(CORSMiddleware, allow_origins=allowed_origins,
                   allow_methods=["*"], allow_headers=["*"])
app.include_router(health.router)
app.include_router(chat.chat_router)
if settings.enable_eval_hooks:
    app.include_router(chat.eval_router)


@app.exception_handler(httpx.HTTPError)
async def upstream_error(request: Request, error: httpx.HTTPError):
    logging.getLogger("agent").error("Upstream failure: %s", type(error).__name__)
    return JSONResponse({"detail": "Backend or TMS unavailable"}, status_code=502)
