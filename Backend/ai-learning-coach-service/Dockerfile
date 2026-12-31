# ai-learning-coach-service : microservice partagé (Python 3.12, FastAPI)
FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY app ./app
RUN useradd --system learnhub && mkdir -p /app/logs && chown learnhub /app/logs
USER learnhub
ENV SERVER_PORT=8087 PYTHONUNBUFFERED=1
VOLUME /app/logs
EXPOSE 8087
HEALTHCHECK --interval=10s --timeout=5s --start-period=20s --retries=12 \
  CMD python -c "import urllib.request as u; u.urlopen('http://localhost:8087/actuator/health', timeout=4)"
CMD ["sh", "-c", "exec uvicorn app.main:app --host 0.0.0.0 --port $SERVER_PORT"]
