"""Tests sans infrastructure : MongoDB simulé (mongomock), microservices Spring et jetons remplacés."""
import mongomock
import pytest
from fastapi.testclient import TestClient

from app import coach, discovery, repository
from app.main import app
from app.planner import build_schedule, remaining_lessons
from app.recommender import recommend
from app.security import User, current_user

CURRICULUM = {"courseTitle": "Spring Cloud", "chapters": [{"position": 1, "lessons": [
    {"id": 2, "title": "Gateway", "durationMin": 50, "position": 2},
    {"id": 1, "title": "Eureka", "durationMin": 30, "position": 1},
    {"id": 3, "title": "Feign", "durationMin": None, "position": 3}]}]}
CATALOG = [
    {"id": 1, "title": "Spring Boot", "description": "API REST Java", "level": "BEGINNER"},
    {"id": 2, "title": "Spring Cloud", "description": "Microservices Java", "level": "INTERMEDIATE"},
    {"id": 3, "title": "Aquarelle", "description": "Peinture", "level": "BEGINNER"}]


@pytest.fixture
def api(monkeypatch):
    enrollment = {"id": 9, "courseId": 1, "suspensionReason": None}

    def fake_get(service, path, token=None, params=None, headers=None):
        if path == "/api/enrollments/me":
            return [enrollment]
        if path.endswith("/progress"):
            return {"progressPercent": 33, "completedLessonIds": [1]}
        return {"content": CATALOG} if path == "/api/courses" else CURRICULUM

    monkeypatch.setattr(repository, "client", mongomock.MongoClient())
    monkeypatch.setattr(discovery, "get", fake_get)
    app.dependency_overrides[current_user] = lambda: User("jeton", student_id=1, roles=["STUDENT"])
    client = TestClient(app)   # sans « with » : ni Eureka ni RabbitMQ ne démarrent
    client.enrollment = enrollment
    yield client
    app.dependency_overrides.clear()


def create(api, **values):
    return api.post("/api/study-plans", json={"studentId": 1, "courseId": 1, "hoursPerWeek": 1, "daysPerWeek": 2, **values})


def test_schedule_keeps_order_and_splits_long_lessons():
    sessions = build_schedule(remaining_lessons(CURRICULUM, {1}), hours_per_week=1, days_per_week=2)
    assert [(s["week"], s["day"], s["minutes"]) for s in sessions] == [(1, 1, 30), (1, 2, 30)]
    assert [l["lessonId"] for l in sessions[1]["lessons"]] == [2, 3]


def test_recommendation_prefers_a_close_subject():
    result = recommend(CATALOG, {1})
    assert [r["courseId"] for r in result] == [2, 3]
    assert "spring" in result[0]["reason"]


def test_crud(api):
    plan = create(api).json()
    assert plan["remainingMinutes"] == 60 and plan["weeks"] == 1
    url = f"/api/study-plans/{plan['id']}"
    assert api.put(url, json={"hoursPerWeek": 0.5, "daysPerWeek": 1}).json()["weeks"] == 2
    assert len(api.get("/api/study-plans?studentId=1").json()) == 1
    assert api.delete(url).status_code == 204
    assert api.get(url).status_code == 404


def test_new_plan_replaces_the_active_one(api):
    create(api), create(api)
    assert sorted(p["status"] for p in api.get("/api/study-plans?studentId=1").json()) == ["ACTIVE", "REPLACED"]


def test_refusals(api):
    assert create(api, studentId=2).status_code == 403
    assert create(api, daysPerWeek=9).status_code == 400
    assert create(api, courseId=77).status_code == 409
    api.enrollment["suspensionReason"] = "ORDER_REFUNDED"
    assert create(api).status_code == 409
    app.dependency_overrides.clear()
    assert create(api).status_code == 401


def test_messages_close_plans_and_can_be_replayed(api):
    create(api)
    for _ in range(2):
        coach.on_enrollment_completed({"studentId": 1, "courseId": 1}, None)
    assert api.get("/api/study-plans?studentId=1").json()[0]["status"] == "COMPLETED"
    body = api.get("/api/students/1/recommendations").json()
    assert body["afterCompletion"]["items"][0]["courseId"] == 2
    create(api)
    coach.on_order_refunded({"studentId": "1", "courseIds": [1]}, None)
    assert api.get("/api/study-plans?studentId=1").json()[0]["status"] == "CANCELLED"
