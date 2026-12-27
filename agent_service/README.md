# Dellivery NDR agent

    python -m venv .venv && . .venv/bin/activate     # Windows: .venv\Scripts\activate
    pip install -r requirements.txt
    cp .env.example .env                             # set ENABLE_EVAL_HOOKS=true
    uvicorn app.main:app --port 8000 --workers 1
    python -m pytest -q

Use one worker: conversation state is held in memory.

Built: folder layout, health, start-conversation hook (English only), Spring client,
read-only TMS client, PII mask, date rule.
Not built: customer-turn hook (returns 501), Groq extraction, LangGraph graph,
other languages, STOP, reminder, AWB sync call.
