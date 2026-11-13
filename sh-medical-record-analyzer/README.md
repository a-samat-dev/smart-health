# sh-medical-record-analyzer

Analyzes a medical record when its patient asks for it, and sends the result on, for sh-medical-record-service
to store and sh-notification-service to tell the patient. A Python worker with no HTTP API: it only talks to RabbitMQ. For now the analysis is mock data, the same
result each time for the same record.

## Messages

All on the `medical-records` topic exchange, as JSON.

| Direction | Routing key              | Queue                                             | Body |
|-----------|--------------------------|---------------------------------------------------|------|
| Reads     | `medical-record.analysis-requested` | `medical-record-analyzer.medical-record-analysis-requested`, which it declares | the whole record from sh-medical-record-service: `"id"`, `"appointmentId"`, `"doctorId"`, `"clientId"`, `"recommendation"`, `"documents"`, `"createdAt"`, `"updatedAt"` |
| Sends     | `medical-record.analyzed` | sh-medical-record-service's and sh-notification-service's | `"medicalRecordId"` and the record's `"appointmentId"`, `"doctorId"` and `"clientId"`, and `"riskLevel"` (`LOW`, `MEDIUM` or `HIGH`), `"summary"`, `"recommendations"`, `"analyzedAt"` |

A message is acknowledged once RabbitMQ has confirmed the result. If analyzing the record or sending the result
fails, such as when no queue takes the result because neither sh-medical-record-service nor sh-notification-service has ever started, it is tried four
times in all, after 1, 2 and 4 seconds, and then moved to `medical-record-analyzer.medical-record-analysis-requested.dlq`. A
message that is not a medical record, such as one without a record id, moves there at once. If RabbitMQ goes away,
the worker connects again by itself, and at start it waits for RabbitMQ with growing pauses.

It logs each record it analyzes, each retry and each message it gives up on.

Once the cause is fixed, such as by starting sh-medical-record-service and sh-notification-service, move the
records in the dead-letter queue back to be analyzed again: in the RabbitMQ management UI
(http://localhost:15672), open `medical-record-analyzer.medical-record-analysis-requested.dlq` and use "Move
messages" to `medical-record-analyzer.medical-record-analysis-requested`.

The code: `medical_record_listener.py` reads the queue and retries, `incoming_messages.py` parses the record,
`medical_record_analyzer.py` analyzes it and `medical_record_notification_publisher.py` sends the result.

## Running

You need [uv](https://docs.astral.sh/uv/) (it installs Python 3.14) and RabbitMQ (`infra/docker-compose.yml`
starts it).

```bash
uv run sh-medical-record-analyzer
```

| Variable                      | Default                               |
|-------------------------------|---------------------------------------|
| `RABBITMQ_URL`                | `amqp://guest:guest@localhost:5672/`  |
| `PREFETCH_COUNT`              | `10`, how many records it works on at once |
| `RETRY_MAX_ATTEMPTS`          | `4`, tries in all before the dead-letter queue |
| `RETRY_INITIAL_DELAY_SECONDS`, `RETRY_MULTIPLIER`, `RETRY_MAX_DELAY_SECONDS` | `1`, `2`, `10` |
| `LOG_LEVEL`                   | `INFO`                                |

To read them from `.env`, run `uv run --env-file .env sh-medical-record-analyzer`.

`python -m sh_medical_record_analyzer` starts it too, which is how a debugger launches it. In VS Code, run
`uv sync` once, then start `Python-MedicalRecordAnalyzer<sh-medical-record-analyzer>` from Run and Debug (F5 to
debug with breakpoints, Ctrl+F5 to just run). Its `(DEBUG logs)` variant also sets `LOG_LEVEL=DEBUG` and steps
into libraries such as aio-pika.

## Tests

```bash
uv run pytest
```

The tests stand in for RabbitMQ with fakes.
