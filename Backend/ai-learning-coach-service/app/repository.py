"""Accès à MongoDB. Deux collections : study_plans, et recommendations liée à un plan par planId."""
from datetime import datetime, timezone

from bson import ObjectId
from bson.errors import InvalidId
from pymongo import DESCENDING, MongoClient

from app import config
from app.errors import ApiError

client = MongoClient(config.MONGO_URL, serverSelectionTimeoutMS=3000)


def _db():
    return client[config.MONGO_DB]


def _out(doc: dict) -> dict:
    doc["id"] = str(doc.pop("_id"))
    return doc


def _oid(plan_id: str) -> ObjectId:
    try:
        return ObjectId(plan_id)
    except InvalidId:
        raise ApiError(404, "Plan d'étude introuvable")


def now() -> datetime:
    return datetime.now(timezone.utc)


def save_plan(plan: dict) -> dict:
    """Un seul plan actif par étudiant et par cours : un nouveau plan remplace l'ancien."""
    _db().study_plans.update_many({"studentId": plan["studentId"], "courseId": plan["courseId"], "status": "ACTIVE"},
                                  {"$set": {"status": "REPLACED", "updatedAt": now()}})
    document = {**plan, "status": "ACTIVE", "createdAt": now(), "updatedAt": now()}
    _db().study_plans.insert_one(document)
    return _out(document)


def get_plan(plan_id: str) -> dict:
    document = _db().study_plans.find_one({"_id": _oid(plan_id)})
    if document is None:
        raise ApiError(404, "Plan d'étude introuvable")
    return _out(document)


def list_plans(student_id: int) -> list[dict]:
    return [_out(d) for d in _db().study_plans.find({"studentId": student_id}).sort("createdAt", DESCENDING)]


def update_plan(plan_id: str, values: dict) -> dict:
    _db().study_plans.update_one({"_id": _oid(plan_id)}, {"$set": {**values, "updatedAt": now()}})
    return get_plan(plan_id)


def delete_plan(plan_id: str) -> None:
    _db().recommendations.delete_many({"planId": plan_id})
    _db().study_plans.delete_one({"_id": _oid(plan_id)})


def close_plans(student_id: int, course_id: int, status: str) -> list[str]:
    """Clôt les plans actifs d'un cours. Rejouable : au second passage, plus aucun plan n'est actif."""
    query = {"studentId": student_id, "courseId": course_id, "status": "ACTIVE"}
    ids = [str(d["_id"]) for d in _db().study_plans.find(query, {"_id": 1})]
    _db().study_plans.update_many(query, {"$set": {"status": status, "updatedAt": now()}})
    return ids


def save_recommendations(student_id: int, source: str, items: list[dict], plan_id: str | None = None) -> dict:
    """Garde la dernière liste par étudiant et par origine."""
    document = {"studentId": student_id, "source": source, "planId": plan_id, "items": items, "generatedAt": now()}
    _db().recommendations.replace_one({"studentId": student_id, "source": source}, document, upsert=True)
    return document


def last_recommendations(student_id: int) -> list[dict]:
    return [_out(d) for d in _db().recommendations.find({"studentId": student_id}).sort("generatedAt", DESCENDING)]


def ping() -> bool:
    try:
        client.admin.command("ping")
        return True
    except Exception:
        return False
