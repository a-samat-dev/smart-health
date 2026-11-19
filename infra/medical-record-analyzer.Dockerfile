FROM python:3.14-slim
WORKDIR /app
COPY sh-medical-record-analyzer/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt
COPY sh-medical-record-analyzer/src ./src
ENV PYTHONPATH=/app/src PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
USER 10001
ENTRYPOINT ["python", "-m", "sh_medical_record_analyzer"]
