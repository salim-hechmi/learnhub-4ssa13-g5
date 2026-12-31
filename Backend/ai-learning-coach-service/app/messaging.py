"""Consommateurs RabbitMQ. Ils tournent dans un thread et se reconnectent seuls si RabbitMQ redémarre."""
import json
import logging
import threading

import jwt
import pika

from app import coach, config
from app.security import decode

log = logging.getLogger("coach.rabbitmq")

# (exchange, routing key, file, traitement)
CONSUMERS = [
    ("learnhub.journey.exchange", "enrollment.completed", "coach.enrollment-completed.queue", coach.on_enrollment_completed),
    ("learnhub.marketplace.exchange", "order.refunded", "coach.order-refunded.queue", coach.on_order_refunded),
]


class ConsumerThread(threading.Thread):
    def __init__(self):
        super().__init__(name="rabbitmq-consumer", daemon=True)
        self._stopping = threading.Event()
        self.connected = False

    def run(self) -> None:
        while not self._stopping.is_set():
            try:
                self._consume()
            except pika.exceptions.AMQPError as error:
                log.warning("RabbitMQ indisponible (%r), nouvel essai dans 5 s", error)
            self.connected = False
            self._stopping.wait(5)

    def stop(self) -> None:
        self._stopping.set()

    def _consume(self) -> None:
        with pika.BlockingConnection(pika.ConnectionParameters(
                config.RABBITMQ_HOST, config.RABBITMQ_PORT, heartbeat=60,
                credentials=pika.PlainCredentials(config.RABBITMQ_USER, config.RABBITMQ_PASSWORD))) as connection:
            channel = connection.channel()
            channel.basic_qos(prefetch_count=1)
            for exchange, key, queue, handler in CONSUMERS:
                self._declare(channel, exchange, key, queue)
                channel.basic_consume(queue, self._callback(handler, queue))
            self.connected = True
            log.info("Consommateurs RabbitMQ prêts")
            while not self._stopping.is_set():
                connection.process_data_events(time_limit=1)

    @staticmethod
    def _declare(channel, exchange: str, key: str, queue: str) -> None:
        """Même topologie que les services Spring : une file, et sa file d'erreurs .dlq."""
        for name in (exchange, exchange + ".dlx"):
            channel.exchange_declare(name, "topic", durable=True)
        channel.queue_declare(queue, durable=True, arguments={
            "x-dead-letter-exchange": exchange + ".dlx", "x-dead-letter-routing-key": f"{queue}.dlq"})
        channel.queue_bind(queue, exchange, key)
        channel.queue_declare(queue + ".dlq", durable=True)
        channel.queue_bind(queue + ".dlq", exchange + ".dlx", f"{queue}.dlq")

    @staticmethod
    def _callback(handler, queue: str):
        def on_message(channel, method, properties, body):
            try:
                handler(json.loads(body), valid_token(properties.headers))
                channel.basic_ack(method.delivery_tag)
            except Exception:
                log.exception("Échec sur %s : message envoyé dans la file .dlq", queue)
                channel.basic_reject(method.delivery_tag, requeue=False)
        return on_message


def valid_token(headers: dict | None) -> str | None:
    """Jeton de l'utilisateur transporté par le message, revérifié. None : traitement en tâche système."""
    value = (headers or {}).get("Authorization")
    if isinstance(value, bytes):
        value = value.decode()
    if not value or not value.startswith("Bearer "):
        return None
    try:
        return decode(value[7:]).token
    except jwt.PyJWTError as error:
        log.warning("Jeton du message refusé (%s)", error)
        return None
