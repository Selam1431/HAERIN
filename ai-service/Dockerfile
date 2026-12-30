FROM python:3.13-slim AS runtime
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
WORKDIR /service
RUN useradd --create-home --uid 10001 haerin
COPY requirements.txt .
RUN pip install -r requirements.txt
COPY app ./app
USER haerin
EXPOSE 8000
# The health check does not call Ollama: without it, explanations fall back.
HEALTHCHECK --interval=15s --timeout=3s --start-period=10s --retries=3 \
  CMD ["python", "-c", "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health', timeout=2)"]
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--limit-concurrency", "8", "--no-access-log", "--no-server-header"]

# docker build --target test ai-service
FROM runtime AS test
USER root
COPY requirements-dev.txt .
RUN pip install -r requirements-dev.txt
COPY tests ./tests
USER haerin
RUN python -m pytest -q -p no:cacheprovider

# The default build must stay the runtime image.
FROM runtime
