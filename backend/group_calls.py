"""Групповые голосовые звонки: каждый участник соединён с каждым (mesh, до 8 человек).

Сервер хранит только, кто сейчас в звонке, и пересылает SDP/ICE между участниками.
Звук идёт напрямую между устройствами (или через TURN), сервер его не видит.
"""
import json
import threading
import time
from uuid import UUID, uuid4

from fastapi import Header, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from typing import Literal

MAX_PARTICIPANTS = 8
STALE_SECONDS = 30

DDL = """
CREATE TABLE IF NOT EXISTS group_calls (
    id TEXT PRIMARY KEY,
    group_id TEXT NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
    started_by TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    created DOUBLE PRECISION NOT NULL, ended DOUBLE PRECISION
);
CREATE INDEX IF NOT EXISTS group_calls_active ON group_calls(group_id, ended);
CREATE TABLE IF NOT EXISTS group_call_members (
    call_id TEXT NOT NULL REFERENCES group_calls(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    joined DOUBLE PRECISION NOT NULL, seen DOUBLE PRECISION NOT NULL,
    muted INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(call_id, profile_id)
);
"""


class Heartbeat(BaseModel):
    model_config = ConfigDict(extra="forbid")
    muted: bool = False


class GroupSignal(BaseModel):
    model_config = ConfigDict(extra="forbid")
    to: str = Field(min_length=36, max_length=36)
    kind: Literal["offer", "answer", "ice"]
    payload: dict


def install_routes(app, connect, current_profile, throttle, push=None, publish=None):
    def send(profile_id, event):
        if publish is not None:
            try: publish(profile_id, event)
            except Exception: pass

    def members_of(db, group_id):
        return [row["profile_id"] for row in db.execute(
            "SELECT profile_id FROM group_members WHERE group_id=?", (group_id,)).fetchall()]

    def require_member(db, actor, group_id):
        if not db.execute("SELECT 1 FROM group_members WHERE group_id=? AND profile_id=?", (group_id, actor)).fetchone():
            raise HTTPException(403, "Ты не участник этой группы")

    def prune(db, call_id, now):
        """Убираем тех, кто пропал без «выхода» (нет heartbeat), и закрываем пустой звонок."""
        db.execute("DELETE FROM group_call_members WHERE call_id=? AND seen<?", (call_id, now - STALE_SECONDS))
        left = db.execute("SELECT COUNT(*) AS n FROM group_call_members WHERE call_id=?", (call_id,)).fetchone()["n"]
        if left == 0:
            db.execute("UPDATE group_calls SET ended=? WHERE id=? AND ended IS NULL", (now, call_id))
        return left

    def active_call(db, group_id, now):
        row = db.execute("SELECT * FROM group_calls WHERE group_id=? AND ended IS NULL ORDER BY created DESC LIMIT 1",
                         (group_id,)).fetchone()
        if row is None:
            return None
        if prune(db, row["id"], now) == 0:
            return None
        return row

    def call_json(db, call):
        people = db.execute("""SELECT p.id,p.name,p.username,p.avatar_url,m.muted,m.joined FROM group_call_members m
            JOIN profiles p ON p.id=m.profile_id WHERE m.call_id=? ORDER BY m.joined""", (call["id"],)).fetchall()
        return {"id": call["id"], "group_id": call["group_id"], "started_by": call["started_by"], "created": call["created"],
                "participants": [{"id": p["id"], "name": p["name"], "username": p["username"] or "",
                                  "avatar_url": p["avatar_url"] or "", "muted": bool(p["muted"])} for p in people]}

    def announce(db, call, change, who):
        """Всем участникам группы: звонок изменился (кто-то вошёл/вышел, начался/закончился)."""
        data = call_json(db, call) if call is not None else None
        count = len(data["participants"]) if data else 0
        event = {"type": "group_event", "group_id": call["group_id"], "kind": "call", "change": change,
                 "call_id": call["id"], "profile": who, "participants": count}
        return [(member, event) for member in members_of(db, call["group_id"])]

    def load_call(db, actor, call_id, joined=True):
        try: call_id = str(UUID(call_id))
        except ValueError: raise HTTPException(404, "Звонок не найден")
        call = db.execute("SELECT * FROM group_calls WHERE id=?", (call_id,)).fetchone()
        if call is None:
            raise HTTPException(404, "Звонок не найден")
        require_member(db, actor, call["group_id"])
        if joined and not db.execute("SELECT 1 FROM group_call_members WHERE call_id=? AND profile_id=?",
                                     (call_id, actor)).fetchone():
            raise HTTPException(409, "Ты не в этом звонке")
        return call

    @app.get("/groups/{group_id}/call")
    def group_call_status(group_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)
        with connect() as db:
            require_member(db, me["id"], str(group_id))
            call = active_call(db, str(group_id), time.time())
            return {"call": call_json(db, call) if call else None}

    @app.post("/groups/{group_id}/call")
    def join_group_call(group_id: UUID, authorization: str | None = Header(default=None)):
        """Начать звонок в группе или войти в уже идущий."""
        me = current_profile(authorization)
        throttle(("group-call", me["id"]), limit=30)
        gid = str(group_id); now = time.time(); started = False
        with connect() as db:
            require_member(db, me["id"], gid)
            call = active_call(db, gid, now)
            if call is None:
                call_id = str(uuid4()); started = True
                db.execute("INSERT INTO group_calls(id,group_id,started_by,created) VALUES(?,?,?,?)", (call_id, gid, me["id"], now))
                call = db.execute("SELECT * FROM group_calls WHERE id=?", (call_id,)).fetchone()
            present = db.execute("SELECT 1 FROM group_call_members WHERE call_id=? AND profile_id=?", (call["id"], me["id"])).fetchone()
            if not present:
                count = db.execute("SELECT COUNT(*) AS n FROM group_call_members WHERE call_id=?", (call["id"],)).fetchone()["n"]
                if count >= MAX_PARTICIPANTS:
                    raise HTTPException(409, f"В звонке уже {MAX_PARTICIPANTS} участников")
                db.execute("INSERT INTO group_call_members(call_id,profile_id,joined,seen) VALUES(?,?,?,?)", (call["id"], me["id"], now, now))
            else:
                db.execute("UPDATE group_call_members SET seen=? WHERE call_id=? AND profile_id=?", (now, call["id"], me["id"]))
            result = call_json(db, call)
            result["me"] = me["id"]
            events = announce(db, call, "started" if started else "joined", me["id"])
            title_row = db.execute("SELECT title FROM groups WHERE id=?", (gid,)).fetchone()
            others = [m for m in members_of(db, gid) if m != me["id"]]
        for member, event in events:
            send(member, event)
        if started and push is not None and hasattr(push, "notify_groups") and others:
            title = title_row["title"] if title_row else "Группа"
            threading.Thread(target=push.notify_groups,
                             args=(others, title, (me["name"] or "Участник") + ": звонок в группе", gid), daemon=True).start()
        return result

    @app.post("/group-calls/{call_id}/heartbeat")
    def group_call_heartbeat(call_id: str, body: Heartbeat, authorization: str | None = Header(default=None)):
        """Раз в 10 секунд: «я ещё тут». В ответ — актуальный список участников."""
        me = current_profile(authorization); now = time.time()
        with connect() as db:
            call = load_call(db, me["id"], call_id)
            if call["ended"] is not None:
                raise HTTPException(409, "Звонок завершён")
            db.execute("UPDATE group_call_members SET seen=?,muted=? WHERE call_id=? AND profile_id=?",
                       (now, 1 if body.muted else 0, call["id"], me["id"]))
            prune(db, call["id"], now)
            return call_json(db, call)

    @app.post("/group-calls/{call_id}/leave")
    def leave_group_call(call_id: str, authorization: str | None = Header(default=None)):
        me = current_profile(authorization); now = time.time()
        with connect() as db:
            call = load_call(db, me["id"], call_id, joined=False)
            db.execute("DELETE FROM group_call_members WHERE call_id=? AND profile_id=?", (call["id"], me["id"]))
            left = prune(db, call["id"], now)
            events = announce(db, call, "ended" if left == 0 else "left", me["id"])
        for member, event in events:
            send(member, event)
        return {"left": True, "participants": left}

    @app.post("/group-calls/{call_id}/signal")
    def group_call_signal(call_id: str, body: GroupSignal, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)
        if len(json.dumps(body.payload, separators=(",", ":"))) > 12000:
            raise HTTPException(413, "Сигнал слишком большой")
        try: target = str(UUID(body.to))
        except ValueError: raise HTTPException(404, "Участник не найден")
        with connect() as db:
            call = load_call(db, me["id"], call_id)
            if call["ended"] is not None:
                raise HTTPException(409, "Звонок завершён")
            if not db.execute("SELECT 1 FROM group_call_members WHERE call_id=? AND profile_id=?", (call["id"], target)).fetchone():
                raise HTTPException(404, "Участник уже вышел")
        send(target, {"type": "group_call_signal", "call_id": call["id"], "group_id": call["group_id"],
                      "peer_id": me["id"], "kind": body.kind, "payload": body.payload})
        return {"relayed": True}
