from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    backend_base_url: str = "http://localhost:8080"
    tms_base_url: str = "https://d2fx6o52qv8n2b.cloudfront.net"
    tms_api_key: str = ""
    enable_eval_hooks: bool = False
    # Comma-separated browser origins, no trailing slash.
    cors_allowed_origins: str = "http://localhost:5173,http://localhost:3000,http://127.0.0.1:5173"
    groq_api_key: str = ""
    groq_model: str = ""
    groq_base_url: str = "https://api.groq.com/openai/v1"
    reminder_seconds: float = 600
    # The backend refuses to retry a failed write for 60 seconds.
    write_retry_seconds: float = 61
    backend_timeout_seconds: float = 120
    # A full NDR sync is about 40 pages at 25 requests a minute.
    sync_timeout_seconds: float = 300


settings = Settings()
