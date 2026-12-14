"""Shorts: push подписчикам о новом видео (с кадром-обложкой) и жалобы модератору.

- Push уходит подписчикам канала с включённым колокольчиком, кроме автора. Ждём обложку до 20 с,
  чтобы в уведомлении был кадр; без обложки push уходит без картинки.
- Жалоба: одна на человека и видео, причина из списка. Приходит сообщением в личный чат с @mukimovmuhammad.
"""
import threading
import time
from uuid import UUID

from fastapi import Header, HTTPException
from pydantic import BaseModel, ConfigDict


MODERATOR = "mukimovmuhammad"
POSTER_WAIT = 20.0
REASONS = {
    "spam": "Спам или реклама",
    "violence": "Насилие или опасные действия",
    "adult": "Откровенный контент",
    "hate": "Оскорбления или травля",
    "copyright": "Нарушение авторских прав",
    "fraud": "Обман или мошенничество",
    "other": "Другое",
}


class ReportInput(BaseModel):
    model_config = ConfigDict(extra="forbid")
    reason: str


def subscribers(db, channel_id, owner_id):
    rows = db.execute("""SELECT s.profile_id FROM channel_subscriptions s WHERE s.channel_id=? AND s.profile_id<>?
        AND NOT EXISTS(SELECT 1 FROM channel_notify_prefs p WHERE p.channel_id=s.channel_id
                       AND p.profile_id=s.profile_id AND p.enabled=0)""", (channel_id, owner_id)).fetchall()
    return [row["profile_id"] for row in rows]


def announce(connect, push, short_id, wait=POSTER_WAIT, step=1.0):
    """Ждёт обложку и рассылает push. Работает в фоне; ошибки не мешают публикации."""
    try:
        if push is None or not push.configured:
            return
        deadline = time.monotonic() + wait
        while True:
            with connect() as db:
                row = db.execute("""SELECT s.channel_id,s.owner_id,s.description,s.poster,s.created,c.title,p.username
                    FROM shorts s JOIN channels c ON c.id=s.channel_id JOIN profiles p ON p.id=s.owner_id
                    WHERE s.id=?""", (short_id,)).fetchone()
                if row is None:
                    return
                if row["poster"] or time.monotonic() >= deadline:
                    subs = subscribers(db, row["channel_id"], row["owner_id"])
                    break
            time.sleep(step)
        if not subs:
            return
        text = " ".join(row["description"].split())
        body = text[:180] if text else "Новое видео в Shorts"
        extra = {"short_id": short_id, "username": row["username"] or "", "created": str(row["created"]),
                 "image": "1" if row["poster"] else "0"}
        push.notify_channels(subs, row["title"], body, row["channel_id"], extra, kind="short")
    except Exception:
        pass


def announce_later(connect, push, short_id):
    if push is not None:
        threading.Thread(target=announce, args=(connect, push, short_id), daemon=True).start()


def install_routes(app, connect, current_profile, throttle, deliver):
    @app.post("/shorts/{short_id}/report")
    def report(short_id: UUID, body: ReportInput, authorization: str | None = Header(default=None)):
        me = current_profile(authorization)["id"]
        if body.reason not in REASONS:
            raise HTTPException(422, "Выбери причину жалобы")
        short = str(short_id)
        with connect() as db:
            row = db.execute("""SELECT s.owner_id,c.title FROM shorts s JOIN channels c ON c.id=s.channel_id
                WHERE s.id=?""", (short,)).fetchone()
            if row is None:
                raise HTTPException(404, "Видео недоступно")
            if row["owner_id"] == me:
                raise HTTPException(400, "Нельзя пожаловаться на своё видео")
            if db.execute("SELECT 1 FROM short_reports WHERE short_id=? AND profile_id=?", (short, me)).fetchone():
                return {"reported": True}
            throttle("short-report:" + me, limit=20)
            added = db.execute("""INSERT INTO short_reports(short_id,profile_id,reason,created) VALUES(?,?,?,?)
                ON CONFLICT DO NOTHING""", (short, me, body.reason, time.time())).rowcount
        if not added:
            return {"reported": True}
        text = (f"Жалоба на Shorts\nКанал: «{row['title']}»\nПричина: {REASONS[body.reason]}\n"
                f"https://mukimov.site/r/{short}")
        deliver(me, text)
        return {"reported": True}
