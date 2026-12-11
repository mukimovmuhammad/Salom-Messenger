"""Истории (stories): фото или видео 9:16, живут ровно 24 часа.

- Фото показывается 3 секунды, видео — до 120 секунд.
- Смотреть может любой вошедший пользователь; в ленте «Чатов» — свои и тех, с кем есть переписка.
- Автор видит, кто посмотрел и кто поставил лайк.
- Через 24 часа история пропадает из всех ответов сразу (фильтр по expires),
  а фоновая очистка удаляет строки из базы и файл с диска.
"""
import hashlib
import logging
import shutil
import time
from uuid import UUID

from fastapi import Header, HTTPException, Query, Request
from fastapi.responses import FileResponse
from pydantic import BaseModel, ConfigDict
from typing import Literal

import media

LIFETIME = 24 * 60 * 60
PHOTO_MS = 3_000
MAX_VIDEO_MS = 120_000
MAX_STORY = 40 * 1024 * 1024
MAX_ACTIVE = 30
PHOTO_TYPES = ("image/jpeg", "image/png", "image/webp")
VIDEO_TYPES = ("video/mp4",)
logger = logging.getLogger(__name__)

DDL = """
CREATE TABLE IF NOT EXISTS stories (
    id TEXT PRIMARY KEY, owner_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    kind TEXT NOT NULL, mime TEXT NOT NULL, size BIGINT NOT NULL, sha256 TEXT NOT NULL,
    duration_ms INTEGER NOT NULL, created DOUBLE PRECISION NOT NULL, expires DOUBLE PRECISION NOT NULL
);
CREATE INDEX IF NOT EXISTS stories_owner ON stories(owner_id, created);
CREATE INDEX IF NOT EXISTS stories_expires ON stories(expires);
CREATE TABLE IF NOT EXISTS story_views (
    story_id TEXT NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
    viewer_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    viewed DOUBLE PRECISION NOT NULL, liked INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(story_id, viewer_id)
);
"""

StoryKind = Literal["photo", "video"]


class LikeInput(BaseModel):
    model_config = ConfigDict(extra="forbid")
    liked: bool


def folder():
    return media.ROOT / "story"


def purge_expired(connect, now=None):
    """Удаляет истёкшие истории: строки просмотров, саму историю и файл. Возвращает число удалённых."""
    now = time.time() if now is None else now
    with connect() as db:
        ids = [row["id"] for row in db.execute(
            "SELECT id FROM stories WHERE expires<=? LIMIT 500", (now,)).fetchall()]
        for story in ids:
            db.execute("DELETE FROM story_views WHERE story_id=?", (story,))
            db.execute("DELETE FROM stories WHERE id=?", (story,))
    for story in ids:
        try:
            (folder() / story).unlink(missing_ok=True)
        except OSError as exc:
            logger.warning("Story file cleanup failed, errno=%s", exc.errno)
    return len(ids)


def story_json(row, me, stats=None):
    item = {"id": row["id"], "owner_id": row["owner_id"], "kind": row["kind"], "mime": row["mime"],
            "size": row["size"], "duration_ms": row["duration_ms"], "created": row["created"],
            "expires": row["expires"], "file_url": f"/stories/{row['id']}/file",
            "viewed": bool(row["viewed"]), "liked": bool(row["liked"])}
    if row["owner_id"] == me and stats is not None:
        item.update(stats.get(row["id"], {"views": 0, "likes": 0}))
    return item


def owner_json(row):
    return {"id": row["owner_id"], "name": row["name"], "username": row["username"] or "",
            "avatar_url": row["avatar_url"] or ""}


STORY_SELECT = """SELECT s.*, p.name, p.username, p.avatar_url,
    v.viewed AS viewed, COALESCE(v.liked, 0) AS liked
    FROM stories s JOIN profiles p ON p.id=s.owner_id AND p.is_active=1
    LEFT JOIN story_views v ON v.story_id=s.id AND v.viewer_id=?"""


def install_routes(app, connect, current_profile, throttle):
    def stats_for(db, owner, now):
        rows = db.execute("""SELECT v.story_id, COUNT(*) AS views, SUM(v.liked) AS likes FROM story_views v
            JOIN stories s ON s.id=v.story_id WHERE s.owner_id=? AND s.expires>? GROUP BY v.story_id""",
                          (owner, now)).fetchall()
        return {row["story_id"]: {"views": row["views"], "likes": int(row["likes"] or 0)} for row in rows}

    def live_story(db, story, me):
        row = db.execute(STORY_SELECT + " WHERE s.id=? AND s.expires>?", (me, story, time.time())).fetchone()
        if row is None:
            raise HTTPException(404, "История недоступна")
        return row

    def grouped(rows, me, stats):
        people = {}
        for row in rows:
            person = people.setdefault(row["owner_id"], {"owner": owner_json(row), "stories": []})
            person["stories"].append(story_json(row, me, stats))
        result = list(people.values())
        for person in result:
            person["all_viewed"] = all(item["viewed"] for item in person["stories"])
            person["latest"] = max(item["created"] for item in person["stories"])
        # Сначала свои, потом непросмотренные, внутри — свежие выше.
        result.sort(key=lambda p: (p["owner"]["id"] != me, p["all_viewed"], -p["latest"]))
        return result

    @app.post("/stories", status_code=201)
    async def upload(request: Request, story_id: UUID = Query(), kind: StoryKind = Query(),
                     duration_ms: int = Query(default=0, ge=0, le=MAX_VIDEO_MS),
                     authorization: str | None = Header(default=None)):
        owner = current_profile(authorization)["id"]
        throttle("story-upload:" + owner, limit=20)
        if kind == "video" and duration_ms < 1000:
            raise HTTPException(400, "Видео должно длиться от 1 секунды до 2 минут")
        if kind == "photo":
            duration_ms = PHOTO_MS
        story = str(story_id)
        root = folder()
        root.mkdir(parents=True, exist_ok=True, mode=0o700)
        if shutil.disk_usage(root).free < 512 * 1024 * 1024 + MAX_STORY:
            raise HTTPException(503, "Хранилище временно недоступно")
        stored, temporary = root / story, root / f"{story}.{time.time_ns()}.part"
        size, head, digest, moved = 0, bytearray(), hashlib.sha256(), False
        try:
            with temporary.open("xb") as stream:
                temporary.chmod(0o600)
                async for chunk in request.stream():
                    size += len(chunk)
                    if size > MAX_STORY:
                        raise HTTPException(413, "История может весить до 40 МБ")
                    head.extend(chunk[:max(0, 4096 - len(head))])
                    digest.update(chunk)
                    stream.write(chunk)
            if size == 0:
                raise HTTPException(400, "Файл пустой")
            mime = media.sniff_mime(bytes(head))
            if mime not in (PHOTO_TYPES if kind == "photo" else VIDEO_TYPES):
                raise HTTPException(415, "Нужно фото (JPEG, PNG, WebP) или видео MP4")
            checksum, now = digest.hexdigest(), time.time()
            with connect() as db:
                db.execute("BEGIN IMMEDIATE")
                media.lock_sender(db, owner)
                existing = db.execute("SELECT owner_id,sha256 FROM stories WHERE id=?", (story,)).fetchone()
                if existing:
                    if (existing["owner_id"], existing["sha256"]) != (owner, checksum):
                        raise HTTPException(409, "Идентификатор истории уже используется")
                    return {"id": story}
                active = db.execute("SELECT COUNT(*) FROM stories WHERE owner_id=? AND expires>?",
                                    (owner, now)).fetchone()[0]
                if active >= MAX_ACTIVE:
                    raise HTTPException(429, "Можно держать до 30 историй одновременно")
                db.execute("INSERT INTO stories(id,owner_id,kind,mime,size,sha256,duration_ms,created,expires)"
                           " VALUES(?,?,?,?,?,?,?,?,?)",
                           (story, owner, kind, mime, size, checksum, duration_ms, now, now + LIFETIME))
                temporary.replace(stored)
                moved = True
        except BaseException:
            if moved:
                stored.unlink(missing_ok=True)
            raise
        finally:
            temporary.unlink(missing_ok=True)
        return {"id": story, "expires": now + LIFETIME}

    @app.get("/stories")
    def feed(authorization: str | None = Header(default=None)):
        """Лента для «Чатов»: свои истории и истории тех, с кем есть переписка."""
        me = current_profile(authorization)["id"]
        now = time.time()
        with connect() as db:
            rows = db.execute(STORY_SELECT + """ WHERE s.expires>? AND (s.owner_id=?
                OR EXISTS(SELECT 1 FROM messages m WHERE m.sender_id=? AND m.recipient_id=s.owner_id)
                OR EXISTS(SELECT 1 FROM messages m WHERE m.sender_id=s.owner_id AND m.recipient_id=?))
                ORDER BY s.created""", (me, now, me, me, me)).fetchall()
            stats = stats_for(db, me, now)
        return {"people": grouped(rows, me, stats)}

    @app.get("/profiles/{profile_id}/stories")
    def person(profile_id: UUID, authorization: str | None = Header(default=None)):
        """Истории любого человека — смотреть может кто угодно."""
        me = current_profile(authorization)["id"]
        now = time.time()
        with connect() as db:
            rows = db.execute(STORY_SELECT + " WHERE s.owner_id=? AND s.expires>? ORDER BY s.created",
                              (me, str(profile_id), now)).fetchall()
            stats = stats_for(db, me, now)
        people = grouped(rows, me, stats)
        return people[0] if people else {"owner": None, "stories": [], "all_viewed": True}

    @app.get("/stories/{story_id}")
    def one(story_id: UUID, authorization: str | None = Header(default=None)):
        """Одна история — для ссылки «Поделиться»."""
        me = current_profile(authorization)["id"]
        with connect() as db:
            row = live_story(db, str(story_id), me)
            stats = stats_for(db, me, time.time()) if row["owner_id"] == me else None
        return {"owner": owner_json(row), "story": story_json(row, me, stats)}

    @app.get("/stories/{story_id}/file")
    def file(story_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        story = str(story_id)
        with connect() as db:
            row = live_story(db, story, me)
        path = folder() / story
        if not path.is_file():
            raise HTTPException(404, "История недоступна")
        return FileResponse(path, media_type=row["mime"],
                            headers={"Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff",
                                     "X-Content-SHA256": row["sha256"]})

    def mark(db, story, me, liked=None):
        now = time.time()
        if liked is None:
            db.execute("""INSERT INTO story_views(story_id,viewer_id,viewed,liked) VALUES(?,?,?,0)
                ON CONFLICT(story_id,viewer_id) DO NOTHING""", (story, me, now))
        else:
            db.execute("""INSERT INTO story_views(story_id,viewer_id,viewed,liked) VALUES(?,?,?,?)
                ON CONFLICT(story_id,viewer_id) DO UPDATE SET liked=excluded.liked""", (story, me, now, int(liked)))

    @app.post("/stories/{story_id}/view")
    def view(story_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        story = str(story_id)
        with connect() as db:
            row = live_story(db, story, me)
            if row["owner_id"] != me:  # свои просмотры не считаем
                mark(db, story, me)
        return {"ok": True}

    @app.put("/stories/{story_id}/like")
    def like(story_id: UUID, body: LikeInput, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        throttle("story-like:" + me, limit=120)
        story = str(story_id)
        with connect() as db:
            row = live_story(db, story, me)
            if row["owner_id"] == me:
                raise HTTPException(400, "Нельзя лайкнуть свою историю")
            mark(db, story, me, body.liked)
        return {"liked": body.liked}

    @app.get("/stories/{story_id}/viewers")
    def viewers(story_id: UUID, authorization: str | None = Header(default=None)):
        """Кто посмотрел: только для автора. Сначала лайкнувшие, потом по времени просмотра."""
        me = current_profile(authorization)["id"]
        story = str(story_id)
        with connect() as db:
            row = live_story(db, story, me)
            if row["owner_id"] != me:
                raise HTTPException(403, "Просмотры видит только автор")
            rows = db.execute("""SELECT p.id,p.name,p.username,p.avatar_url,v.viewed,v.liked FROM story_views v
                JOIN profiles p ON p.id=v.viewer_id AND p.is_active=1 WHERE v.story_id=?
                ORDER BY v.liked DESC, v.viewed DESC LIMIT 500""", (story,)).fetchall()
        people = [{"id": r["id"], "name": r["name"], "username": r["username"] or "",
                   "avatar_url": r["avatar_url"] or "", "viewed": r["viewed"], "liked": bool(r["liked"])} for r in rows]
        return {"views": len(people), "likes": sum(p["liked"] for p in people), "viewers": people}

    @app.delete("/stories/{story_id}")
    def delete(story_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        story = str(story_id)
        with connect() as db:
            row = db.execute("SELECT owner_id FROM stories WHERE id=?", (story,)).fetchone()
            if row is None or row["owner_id"] != me:
                raise HTTPException(404, "История недоступна")
            db.execute("DELETE FROM story_views WHERE story_id=?", (story,))
            db.execute("DELETE FROM stories WHERE id=?", (story,))
        (folder() / story).unlink(missing_ok=True)
        return {"ok": True}
