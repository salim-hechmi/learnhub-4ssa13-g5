"""AI Learning Coach : microservice partagé du groupe, en Python (FastAPI + MongoDB)."""
import asyncio
import logging
from contextlib import asynccontextmanager
from datetime import datetime, timezone

from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from app import coach, config, discovery, repository
from app.errors import ApiError
from app.messaging import ConsumerThread
from app.security import User, current_user

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s : %(message)s")
for noisy in ("pika", "httpx"):
    logging.getLogger(noisy).setLevel(logging.WARNING)


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.consumer = ConsumerThread()
    app.state.consumer.start()
    registration = asyncio.create_task(discovery.register_until_success())
    yield
    registration.cancel()
    app.state.consumer.stop()
    await discovery.unregister()


# /v3/api-docs : même chemin que springdoc, donc le Swagger unifié de la Gateway fonctionne sans changement
app = FastAPI(title="AI Learning Coach API", version="1.0.0", lifespan=lifespan,
              description="Plans d'étude et recommandations. Microservice partagé, en Python (FastAPI, MongoDB).",
              openapi_url="/v3/api-docs", docs_url="/swagger-ui.html", servers=[{"url": "/"}])


class Availability(BaseModel):
    hoursPerWeek: float = Field(gt=0, le=60, examples=[5])
    daysPerWeek: int = Field(ge=1, le=7, examples=[3])


class PlanRequest(Availability):
    studentId: int = Field(gt=0, examples=[1])
    courseId: int = Field(gt=0, examples=[1])


# ---------- Plans d'étude (CRUD) ----------

@app.post("/api/study-plans", status_code=201, tags=["Plans d'étude"],
          summary="[Sync 1 : learning-journey + course] Générer un plan d'étude")
def create_plan(body: PlanRequest, user: User = Depends(current_user)):
    user.require_student(body.studentId)
    return coach.create_plan(body.studentId, body.courseId, body.hoursPerWeek, body.daysPerWeek, user.token)


@app.get("/api/study-plans", tags=["Plans d'étude"], summary="Lister les plans d'un étudiant")
def list_plans(studentId: int, user: User = Depends(current_user)):
    user.require_student(studentId)
    return repository.list_plans(studentId)


def owned_plan(plan_id: str, user: User = Depends(current_user)) -> dict:
    plan = repository.get_plan(plan_id)
    user.require_student(plan["studentId"])
    return plan


@app.get("/api/study-plans/{plan_id}", tags=["Plans d'étude"], summary="Consulter un plan")
def get_plan(plan: dict = Depends(owned_plan)):
    return plan


@app.put("/api/study-plans/{plan_id}", tags=["Plans d'étude"], summary="Changer la disponibilité et recalculer le plan")
def update_plan(body: Availability, plan: dict = Depends(owned_plan), user: User = Depends(current_user)):
    return coach.update_plan(plan, body.hoursPerWeek, body.daysPerWeek, user.token)


@app.delete("/api/study-plans/{plan_id}", status_code=204, tags=["Plans d'étude"], summary="Supprimer un plan")
def delete_plan(plan: dict = Depends(owned_plan)):
    repository.delete_plan(plan["id"])


# ---------- Recommandations ----------

@app.get("/api/students/{student_id}/recommendations", tags=["Recommandations"],
         summary="[Sync 2 : learning-journey + course] Cours conseillés")
def recommendations(student_id: int, user: User = Depends(current_user)):
    """`current` : calcul immédiat. `afterCompletion` : préparé par RabbitMQ à la fin d'un cours."""
    user.require_student(student_id)
    current = coach.recommendations(student_id, user.token)
    saved = next((r for r in repository.last_recommendations(student_id) if r["source"] == "COURSE_COMPLETED"), None)
    return {"studentId": student_id, "current": current["items"], "afterCompletion": saved}


# ---------- Supervision (mêmes chemins que Spring Boot Actuator) ----------

@app.get("/actuator/health", tags=["Supervision"])
def health(request: Request):
    mongo = repository.ping()
    rabbit = request.app.state.consumer.connected
    body = {"status": "UP" if mongo else "DOWN", "components": {
        "mongo": {"status": "UP" if mongo else "DOWN"}, "rabbit": {"status": "UP" if rabbit else "DOWN"}}}
    return JSONResponse(body, status_code=200 if mongo else 503)


@app.get("/actuator/info", tags=["Supervision"])
def info():
    return {"app": {"name": config.APP_NAME, "version": app.version, "technology": "Python / FastAPI / MongoDB",
                    "team": "4SSA13 - Groupe G5 - ESPRIT"}}


# ---------- Erreurs : même format JSON que les services Spring ----------

def _error(request: Request, status: int, message: str) -> JSONResponse:
    return JSONResponse({"timestamp": datetime.now(timezone.utc).isoformat(), "status": status,
                         "message": message, "path": request.url.path}, status_code=status)


@app.exception_handler(ApiError)
def api_error(request: Request, error: ApiError):
    return _error(request, error.status, error.message)


@app.exception_handler(RequestValidationError)
def validation_error(request: Request, error: RequestValidationError):
    details = ", ".join(f"{e['loc'][-1]} : {e['msg']}" for e in error.errors())
    return _error(request, 400, f"Données invalides : {details}")
