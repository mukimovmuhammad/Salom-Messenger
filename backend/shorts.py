"""Shorts: короткие вертикальные видео (до 120 с, MP4 до 30 МБ) от имени канала.

- Публикует только владелец канала. Видео хранится, пока автор его не удалит.
- Лента: сначала непросмотренные из подписок, потом популярные за неделю, потом новые; просмотренные — в конце.
- Лайки, комментарии, просмотры (один на человека), теги из #хэштегов в описании.
- Раздел «Shorts» внутри канала, подборка по тегу и поиск (SmartSearch).
- Push подписчикам о новом видео и жалобы — в short_notify.py.
"""
import hashlib
import re
import shutil
import time
from urllib.parse import unquote
from uuid import UUID, uuid4

from fastapi import Header, HTTPException, Query, Request
from fastapi.responses import FileResponse
from pydantic import BaseModel, ConfigDict, Field

import media
import short_notify

MAX_SHORT = 30 * 1024 * 1024
MAX_POSTER = 512 * 1024
MAX_DURATION_MS = 120_000
MAX_DESCRIPTION = 2000
MAX_TAGS = 10
PAGE = 10
POPULAR_WINDOW = 7 * 24 * 60 * 60
IMAGE_BASE = "https://mukimov.site/salom/api/channel-images/"
TAG = re.compile(r"#(\w{2,32})", re.UNICODE)

DDL = """
CREATE TABLE IF NOT EXISTS shorts (
    id TEXT PRIMARY KEY, channel_id TEXT NOT NULL REFERENCES channels(id) ON DELETE CASCADE,
    owner_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    description TEXT NOT NULL DEFAULT '', mime TEXT NOT NULL, size BIGINT NOT NULL, sha256 TEXT NOT NULL,
    duration_ms INTEGER NOT NULL, width INTEGER NOT NULL DEFAULT 0, height INTEGER NOT NULL DEFAULT 0,
    poster INTEGER NOT NULL DEFAULT 0, created DOUBLE PRECISION NOT NULL
);
CREATE INDEX IF NOT EXISTS shorts_channel ON shorts(channel_id, created);
CREATE INDEX IF NOT EXISTS shorts_created ON shorts(created);
CREATE TABLE IF NOT EXISTS short_tags (
    short_id TEXT NOT NULL REFERENCES shorts(id) ON DELETE CASCADE, tag TEXT NOT NULL,
    PRIMARY KEY(short_id, tag)
);
CREATE INDEX IF NOT EXISTS short_tags_tag ON short_tags(tag);
CREATE TABLE IF NOT EXISTS short_likes (
    short_id TEXT NOT NULL REFERENCES shorts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    PRIMARY KEY(short_id, profile_id)
);
CREATE TABLE IF NOT EXISTS short_views (
    short_id TEXT NOT NULL REFERENCES shorts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    viewed DOUBLE PRECISION NOT NULL, PRIMARY KEY(short_id, profile_id)
);
CREATE TABLE IF NOT EXISTS short_comments (
    id TEXT PRIMARY KEY, short_id TEXT NOT NULL REFERENCES shorts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    body TEXT NOT NULL, created DOUBLE PRECISION NOT NULL, edited DOUBLE PRECISION
);
CREATE INDEX IF NOT EXISTS short_comments_short ON short_comments(short_id, created);
CREATE TABLE IF NOT EXISTS short_reports (
    short_id TEXT NOT NULL REFERENCES shorts(id) ON DELETE CASCADE,
    profile_id TEXT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    reason TEXT NOT NULL, created DOUBLE PRECISION NOT NULL, PRIMARY KEY(short_id, profile_id)
);
"""

# me передаётся дважды (liked, viewed) и ещё раз (subscribed).
SELECT = """SELECT s.id,s.channel_id,s.owner_id,s.description,s.duration_ms,s.width,s.height,s.poster,s.created,
    c.title AS channel_title,
    (SELECT revision FROM channel_images WHERE channel_id=c.id AND kind='avatar') AS avatar_revision,
    (SELECT COUNT(*) FROM short_views v WHERE v.short_id=s.id) AS views,
    (SELECT COUNT(*) FROM short_likes l WHERE l.short_id=s.id) AS likes,
    (SELECT COUNT(*) FROM short_comments k WHERE k.short_id=s.id) AS comments,
    CASE WHEN EXISTS(SELECT 1 FROM short_likes l WHERE l.short_id=s.id AND l.profile_id=?) THEN 1 ELSE 0 END AS liked,
    CASE WHEN EXISTS(SELECT 1 FROM short_views v WHERE v.short_id=s.id AND v.profile_id=?) THEN 1 ELSE 0 END AS viewed,
    CASE WHEN EXISTS(SELECT 1 FROM channel_subscriptions cs WHERE cs.channel_id=s.channel_id AND cs.profile_id=?)
         THEN 1 ELSE 0 END AS subscribed
    FROM shorts s JOIN channels c ON c.id=s.channel_id
    JOIN profiles owner ON owner.id=s.owner_id AND owner.is_active=1"""


class LikeInput(BaseModel):
    model_config = ConfigDict(extra="forbid")
    liked: bool


class CommentInput(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    body: str = Field(min_length=1, max_length=1000)


def folder():
    return media.ROOT / "shorts"


def tags_of(description: str) -> list[str]:
    seen = []
    for tag in TAG.findall(description):
        tag = tag.casefold()
        if tag not in seen:
            seen.append(tag)
    return seen[:MAX_TAGS]


def short_json(row, tags):
    revision = row["avatar_revision"]
    return {"id": row["id"], "description": row["description"], "tags": tags,
            "duration_ms": row["duration_ms"], "width": row["width"], "height": row["height"],
            "poster": bool(row["poster"]), "created": row["created"],
            "views": row["views"], "likes": row["likes"], "comments": row["comments"],
            "liked": bool(row["liked"]), "viewed": bool(row["viewed"]),
            "channel": {"id": row["channel_id"], "title": row["channel_title"], "owner_id": row["owner_id"],
                        "subscribed": bool(row["subscribed"]),
                        "avatar_url": f"{IMAGE_BASE}{row['channel_id']}/avatar/{revision}.jpg" if revision else ""}}


def install_routes(app, connect, current_profile, throttle, push=None):
    def tags_for(db, ids):
        result = {item: [] for item in ids}
        if ids:
            marks = ",".join("?" for _ in ids)
            for row in db.execute(f"SELECT short_id,tag FROM short_tags WHERE short_id IN ({marks}) ORDER BY tag", ids):
                result[row["short_id"]].append(row["tag"])
        return result

    def page(db, rows):
        rows = list(rows)
        tags = tags_for(db, [row["id"] for row in rows[:PAGE]])
        return {"shorts": [short_json(row, tags[row["id"]]) for row in rows[:PAGE]], "has_more": len(rows) > PAGE}

    def one_row(db, me, short_id):
        row = db.execute(SELECT + " WHERE s.id=?", (me, me, me, short_id)).fetchone()
        if row is None:
            raise HTTPException(404, "Видео недоступно")
        return row

    @app.post("/channels/{channel_id}/shorts", status_code=201)
    async def upload(channel_id: UUID, request: Request, short_id: UUID = Query(),
                     duration_ms: int = Query(ge=1000, le=MAX_DURATION_MS),
                     width: int = Query(default=0, ge=0, le=4096), height: int = Query(default=0, ge=0, le=4096),
                     description: str = Header(default="", alias="X-Salom-Description", max_length=8000),
                     authorization: str | None = Header(default=None)):
        """Видео MP4 от имени своего канала. Описание — в заголовке (URL-кодировано), до 2000 символов."""
        me = current_profile(authorization)["id"]
        throttle("short-upload:" + me, limit=10)
        text = unquote(description).strip()
        if len(text) > MAX_DESCRIPTION:
            raise HTTPException(422, "Описание — до 2000 символов")
        channel, short = str(channel_id), str(short_id)
        with connect() as db:
            row = db.execute("SELECT owner_id FROM channels WHERE id=?", (channel,)).fetchone()
            if row is None:
                raise HTTPException(404, "Канал недоступен")
            if row["owner_id"] != me:
                raise HTTPException(403, "Публиковать Shorts может владелец канала")
        root = folder()
        root.mkdir(parents=True, exist_ok=True, mode=0o700)
        if shutil.disk_usage(root).free < 512 * 1024 * 1024 + MAX_SHORT:
            raise HTTPException(503, "Хранилище временно недоступно")
        stored, temporary = root / short, root / f"{short}.{time.time_ns()}.part"
        size, head, digest, moved = 0, bytearray(), hashlib.sha256(), False
        try:
            with temporary.open("xb") as stream:
                temporary.chmod(0o600)
                async for chunk in request.stream():
                    size += len(chunk)
                    if size > MAX_SHORT:
                        raise HTTPException(413, "Видео может весить до 30 МБ")
                    head.extend(chunk[:max(0, 4096 - len(head))])
                    digest.update(chunk)
                    stream.write(chunk)
            if size == 0:
                raise HTTPException(400, "Файл пустой")
            if media.sniff_mime(bytes(head)) != "video/mp4":
                raise HTTPException(415, "Нужно видео MP4")
            checksum, now = digest.hexdigest(), time.time()
            with connect() as db:
                db.execute("BEGIN IMMEDIATE")
                media.lock_sender(db, me)
                existing = db.execute("SELECT owner_id,sha256 FROM shorts WHERE id=?", (short,)).fetchone()
                if existing:
                    if (existing["owner_id"], existing["sha256"]) != (me, checksum):
                        raise HTTPException(409, "Идентификатор видео уже используется")
                    return {"id": short}
                db.execute("""INSERT INTO shorts(id,channel_id,owner_id,description,mime,size,sha256,duration_ms,width,height,created)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?)""",
                           (short, channel, me, text, "video/mp4", size, checksum, duration_ms, width, height, now))
                for tag in tags_of(text):
                    db.execute("INSERT INTO short_tags(short_id,tag) VALUES(?,?)", (short, tag))
                temporary.replace(stored)
                moved = True
        except BaseException:
            if moved:
                stored.unlink(missing_ok=True)
            raise
        finally:
            temporary.unlink(missing_ok=True)
        short_notify.announce_later(connect, push, short)
        return {"id": short, "created": now}

    @app.put("/shorts/{short_id}/poster")
    async def put_poster(short_id: UUID, request: Request, authorization: str | None = Header(default=None)):
        """Кадр-обложка (JPEG): для сетки канала и push."""
        me = current_profile(authorization)["id"]
        short = str(short_id)
        with connect() as db:
            row = db.execute("SELECT owner_id FROM shorts WHERE id=?", (short,)).fetchone()
            if row is None:
                raise HTTPException(404, "Видео недоступно")
            if row["owner_id"] != me:
                raise HTTPException(403, "Обложку меняет автор")
        data = bytearray()
        async for chunk in request.stream():
            if len(data) + len(chunk) > MAX_POSTER:
                raise HTTPException(413, "Обложка слишком большая")
            data.extend(chunk)
        if len(data) < 12 or not data.startswith(b"\xff\xd8\xff"):
            raise HTTPException(400, "Нужна картинка JPEG")
        path = folder() / f"{short}.jpg"
        path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        path.write_bytes(bytes(data))
        with connect() as db:
            db.execute("UPDATE shorts SET poster=1 WHERE id=?", (short,))
        return {"poster": True}

    @app.get("/shorts/feed")
    def feed(offset: int = Query(default=0, ge=0, le=5000), authorization: str | None = Header(default=None)):
        """Сначала новое из подписок, затем популярное за неделю, затем новое; просмотренное — в конце."""
        me = current_profile(authorization)["id"]
        since = time.time() - POPULAR_WINDOW
        with connect() as db:
            rows = db.execute(f"""SELECT * FROM ({SELECT}) f ORDER BY
                CASE WHEN f.viewed=1 THEN 3 WHEN f.subscribed=1 THEN 0 WHEN f.created>=? THEN 1 ELSE 2 END,
                CASE WHEN f.subscribed=0 AND f.viewed=0 AND f.created>=? THEN f.likes*3+f.comments*2+f.views ELSE 0 END DESC,
                f.created DESC, f.id LIMIT ? OFFSET ?""", (me, me, me, since, since, PAGE + 1, offset)).fetchall()
            return page(db, rows)

    @app.get("/channels/{channel_id}/shorts")
    def channel_shorts(channel_id: UUID, offset: int = Query(default=0, ge=0, le=5000),
                       authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        with connect() as db:
            rows = db.execute(SELECT + " WHERE s.channel_id=? ORDER BY s.created DESC,s.id LIMIT ? OFFSET ?",
                              (me, me, me, str(channel_id), PAGE + 1, offset)).fetchall()
            return page(db, rows)

    @app.get("/shorts/tags/{tag}")
    def by_tag(tag: str, offset: int = Query(default=0, ge=0, le=5000), authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        key = tag.lstrip("#").casefold()[:32]
        with connect() as db:
            rows = db.execute(SELECT + """ WHERE EXISTS(SELECT 1 FROM short_tags t WHERE t.short_id=s.id AND t.tag=?)
                ORDER BY s.created DESC,s.id LIMIT ? OFFSET ?""", (me, me, me, key, PAGE + 1, offset)).fetchall()
            return page(db, rows)

    @app.get("/shorts/search")
    def search(q: str = Query(min_length=1, max_length=60), offset: int = Query(default=0, ge=0, le=5000),
               authorization: str | None = Header(default=None)):
        """SmartSearch: тег (#горы), слово в описании или название канала. Сначала точный тег, потом популярные."""
        me = current_profile(authorization)["id"]
        text = q.strip().lstrip("#").casefold()[:60]
        if not text:
            return {"shorts": [], "has_more": False}
        like = "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"
        with connect() as db:
            lower = "LOWER" if isinstance(db, media.PostgresConnection) else "unicode_lower"
            rows = db.execute(SELECT + f""" WHERE EXISTS(SELECT 1 FROM short_tags t WHERE t.short_id=s.id AND t.tag=?)
                OR {lower}(s.description) LIKE ? ESCAPE '!' OR c.title_key LIKE ? ESCAPE '!'
                ORDER BY CASE WHEN EXISTS(SELECT 1 FROM short_tags t WHERE t.short_id=s.id AND t.tag=?) THEN 0 ELSE 1 END,
                likes DESC, s.created DESC, s.id LIMIT ? OFFSET ?""",
                (me, me, me, text, like, like, text, PAGE + 1, offset)).fetchall()
            return page(db, rows)

    @app.get("/shorts/{short_id}")
    def one(short_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        with connect() as db:
            row = one_row(db, me, str(short_id))
            return short_json(row, tags_for(db, [row["id"]])[row["id"]])

    def send_file(short_id, suffix, mime, authorization):
        me = current_profile(authorization)["id"]
        with connect() as db:
            one_row(db, me, short_id)
        path = folder() / (short_id + suffix)
        if not path.is_file():
            raise HTTPException(404, "Видео недоступно")
        return FileResponse(path, media_type=mime, headers={"Cache-Control": "private, max-age=86400",
                                                            "X-Content-Type-Options": "nosniff"})

    @app.get("/shorts/{short_id}/file")
    def file(short_id: UUID, authorization: str | None = Header(default=None)):
        return send_file(str(short_id), "", "video/mp4", authorization)

    @app.get("/shorts/{short_id}/poster")
    def poster(short_id: UUID, authorization: str | None = Header(default=None)):
        return send_file(str(short_id), ".jpg", "image/jpeg", authorization)

    @app.post("/shorts/{short_id}/view")
    def view(short_id: UUID, authorization: str | None = Header(default=None)):
        """Один просмотр на человека; повтор ничего не меняет."""
        me = current_profile(authorization)["id"]
        with connect() as db:
            one_row(db, me, str(short_id))
            db.execute("INSERT INTO short_views(short_id,profile_id,viewed) VALUES(?,?,?) ON CONFLICT DO NOTHING",
                       (str(short_id), me, time.time()))
            return {"views": db.execute("SELECT COUNT(*) AS n FROM short_views WHERE short_id=?", (str(short_id),)).fetchone()["n"]}

    @app.put("/shorts/{short_id}/like")
    def like(short_id: UUID, body: LikeInput, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        short = str(short_id)
        with connect() as db:
            one_row(db, me, short)
            if body.liked:
                db.execute("INSERT INTO short_likes(short_id,profile_id) VALUES(?,?) ON CONFLICT DO NOTHING", (short, me))
            else:
                db.execute("DELETE FROM short_likes WHERE short_id=? AND profile_id=?", (short, me))
            likes = db.execute("SELECT COUNT(*) AS n FROM short_likes WHERE short_id=?", (short,)).fetchone()["n"]
        return {"liked": body.liked, "likes": likes}

    @app.get("/shorts/{short_id}/comments")
    def comments(short_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        with connect() as db:
            one_row(db, me, str(short_id))
            rows = db.execute("""SELECT k.id,k.body,k.created,k.edited,k.profile_id,p.name,p.username,p.avatar_url
                FROM short_comments k JOIN profiles p ON p.id=k.profile_id WHERE k.short_id=?
                ORDER BY k.created DESC LIMIT 200""", (str(short_id),)).fetchall()
        return {"comments": [{"id": r["id"], "body": r["body"], "created": r["created"], "edited": r["edited"],
                              "author": r["name"] or r["username"] or "Участник", "username": r["username"] or "",
                              "avatar_url": r["avatar_url"] or "", "mine": r["profile_id"] == me} for r in rows]}

    @app.post("/shorts/{short_id}/comments", status_code=201)
    def comment(short_id: UUID, body: CommentInput, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        throttle("short-comment:" + me, limit=30)
        comment_id, now = str(uuid4()), time.time()
        with connect() as db:
            one_row(db, me, str(short_id))
            db.execute("INSERT INTO short_comments(id,short_id,profile_id,body,created) VALUES(?,?,?,?,?)",
                       (comment_id, str(short_id), me, body.body, now))
        return {"id": comment_id, "created": now}

    def own_comment(db, me, comment_id, allow_channel_owner=False):
        row = db.execute("""SELECT k.profile_id,s.owner_id FROM short_comments k JOIN shorts s ON s.id=k.short_id
            WHERE k.id=?""", (comment_id,)).fetchone()
        if row is None:
            raise HTTPException(404, "Комментарий не найден")
        if row["profile_id"] != me and not (allow_channel_owner and row["owner_id"] == me):
            raise HTTPException(403, "Это не твой комментарий")

    @app.put("/short-comments/{comment_id}")
    def edit_comment(comment_id: UUID, body: CommentInput, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        with connect() as db:
            own_comment(db, me, str(comment_id))
            db.execute("UPDATE short_comments SET body=?,edited=? WHERE id=?", (body.body, time.time(), str(comment_id)))
        return {"id": str(comment_id), "body": body.body}

    @app.delete("/short-comments/{comment_id}")
    def delete_comment(comment_id: UUID, authorization: str | None = Header(default=None)):
        """Удалить может автор комментария или автор видео."""
        me = current_profile(authorization)["id"]
        with connect() as db:
            own_comment(db, me, str(comment_id), allow_channel_owner=True)
            db.execute("DELETE FROM short_comments WHERE id=?", (str(comment_id),))
        return {"deleted": True}

    @app.delete("/shorts/{short_id}")
    def delete(short_id: UUID, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        short = str(short_id)
        with connect() as db:
            row = db.execute("SELECT owner_id FROM shorts WHERE id=?", (short,)).fetchone()
            if row is None:
                raise HTTPException(404, "Видео недоступно")
            if row["owner_id"] != me:
                raise HTTPException(403, "Удалить может автор")
            for table in ("short_tags", "short_likes", "short_views", "short_comments", "short_reports"):
                db.execute(f"DELETE FROM {table} WHERE short_id=?", (short,))
            db.execute("DELETE FROM shorts WHERE id=?", (short,))
        (folder() / short).unlink(missing_ok=True)
        (folder() / f"{short}.jpg").unlink(missing_ok=True)
        return {"deleted": True}
