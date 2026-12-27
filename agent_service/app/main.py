from fastapi import FastAPI

from app.api import eval as eval_api
from app.api import health
from app.config import settings

app = FastAPI(title="Dellivery NDR agent")
app.include_router(health.router)
if settings.enable_eval_hooks:
    app.include_router(eval_api.router)
