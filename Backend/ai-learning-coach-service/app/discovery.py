"""Eureka : enregistrement du service et découverte des microservices Spring."""
import asyncio
import logging
import random

import httpx
import py_eureka_client.eureka_client as eureka

from app import config
from app.errors import ApiError

log = logging.getLogger("coach.eureka")


async def register() -> None:
    host = {"instance_ip": config.INSTANCE_HOST, "instance_host": config.INSTANCE_HOST} if config.INSTANCE_HOST else {}
    await eureka.init_async(eureka_server=config.EUREKA_URL, app_name=config.APP_NAME, instance_port=config.PORT,
                            renewal_interval_in_secs=10, duration_in_secs=30,
                            health_check_url="/actuator/health", status_page_url="/actuator/info", **host)


async def register_until_success() -> None:
    """Eureka peut démarrer après ce service : on réessaie toutes les 5 secondes."""
    while True:
        try:
            return await register()
        except Exception as error:
            log.warning("Eureka injoignable (%r), nouvel essai dans 5 s", error)
            await asyncio.sleep(5)


async def unregister() -> None:
    if eureka.get_client():
        await eureka.stop_async()


def instances(service: str) -> list[str]:
    """Adresses des instances UP du service, lues dans le registre Eureka."""
    client = eureka.get_client()
    if client is None or client.applications is None:   # registre pas encore chargé
        return []
    app = client.applications.get_application(service.upper())
    return [f"http://{i.ipAddr}:{i.port.port}" for i in app.up_instances] if app else []


def get(service: str, path: str, token: str | None = None, params: dict | None = None,
        headers: dict | None = None):
    """GET vers un microservice Spring. Répartit la charge et essaie une autre instance en cas de panne."""
    urls = instances(service)
    random.shuffle(urls)
    headers = dict(headers or {})
    if token:
        headers["Authorization"] = f"Bearer {token}"   # propagation du jeton de l'utilisateur
    for url in urls:
        try:
            response = httpx.get(url + path, headers=headers, params=params, timeout=4)
        except httpx.TransportError:
            continue
        if response.status_code >= 500:
            continue
        if response.status_code == 404:
            raise ApiError(404, f"Introuvable dans {service}")
        if response.status_code in (401, 403):
            raise ApiError(403, f"Accès refusé par {service}")
        if response.is_error:
            raise ApiError(502, f"Réponse inattendue de {service}")
        return response.json()
    raise ApiError(503, f"{service} est momentanément indisponible")
