from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    backend_base_url: str = "http://localhost:8080"
    tms_base_url: str = "https://d2fx6o52qv8n2b.cloudfront.net"
    enable_eval_hooks: bool = False
    groq_api_key: str = ""
    groq_model: str = ""
    reminder_minutes: int = 10
    # Writes may sit behind TMS retries and the backend rate limiter.
    backend_timeout_seconds: float = 90


settings = Settings()
