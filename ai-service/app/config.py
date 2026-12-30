"""Settings from environment variables. Invalid values stop the service."""
from dataclasses import dataclass
import os


@dataclass(frozen=True)
class Settings:
    ollama_url: str = "http://host.docker.internal:11434"
    model: str = "gemma3:4b"
    # Small limits, because the model needs almost 3 GB on a 16 GB laptop.
    context_size: int = 2048
    max_tokens: int = 80
    timeout_seconds: float = 25
    # How long Ollama keeps the model in memory after an answer
    keep_alive: str = "30s"
    # Recipe search. This model is small (about 0.4 GB) and fast.
    embedding_model: str = "nomic-embed-text:latest"
    embedding_timeout_seconds: float = 15
    embedding_keep_alive: str = "1m"

    def __post_init__(self):
        if not self.ollama_url.startswith(("http://", "https://")):
            raise ValueError("OLLAMA_URL must start with http:// or https://")
        if not 512 <= self.context_size <= 8192:
            raise ValueError("AI_CONTEXT_SIZE must be from 512 to 8192")
        if not 16 <= self.max_tokens <= 512:
            raise ValueError("AI_MAX_TOKENS must be from 16 to 512")
        if not 0 < self.timeout_seconds <= 120:
            raise ValueError("AI_TIMEOUT_SECONDS must be from 0 to 120")
        if not 0 < self.embedding_timeout_seconds <= 120:
            raise ValueError("AI_EMBEDDING_TIMEOUT_SECONDS must be from 0 to 120")


def load_settings(env=os.environ) -> Settings:
    defaults = Settings()
    return Settings(
        ollama_url=env.get("OLLAMA_URL", defaults.ollama_url).rstrip("/"),
        model=env.get("AI_MODEL", defaults.model),
        context_size=int(env.get("AI_CONTEXT_SIZE", defaults.context_size)),
        max_tokens=int(env.get("AI_MAX_TOKENS", defaults.max_tokens)),
        timeout_seconds=float(
            env.get("AI_TIMEOUT_SECONDS", defaults.timeout_seconds)),
        keep_alive=env.get("AI_KEEP_ALIVE", defaults.keep_alive),
        embedding_model=env.get(
            "AI_EMBEDDING_MODEL", defaults.embedding_model),
        embedding_timeout_seconds=float(
            env.get("AI_EMBEDDING_TIMEOUT_SECONDS",
                    defaults.embedding_timeout_seconds)),
        embedding_keep_alive=env.get(
            "AI_EMBEDDING_KEEP_ALIVE", defaults.embedding_keep_alive),
    )
