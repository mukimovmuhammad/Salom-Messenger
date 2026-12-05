"""Parallel load test against a real uvicorn server.

Creates a temporary SQLite DB with profiles, boots uvicorn on 127.0.0.1:8902,
then fires concurrent message/group requests from a thread pool and reports
latency percentiles and error counts.

Run from the backend directory:
    .venv/Scripts/python.exe load_parallel.py
"""
import hashlib
import os
import sqlite3
import statistics
import subprocess
import sys
import tempfile
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from uuid import uuid4

import requests

HOST = "127.0.0.1"
PORT = 8902
BASE = f"http://{HOST}:{PORT}"
USERS = 30
WORKERS = 16
OPS_PER_WORKER = 15


def build_db(path: Path):
    con = sqlite3.connect(path)
    con.execute("""CREATE TABLE profiles (
        id TEXT PRIMARY KEY, token_hash TEXT NOT NULL UNIQUE, name TEXT NOT NULL,
        username TEXT, username_key TEXT UNIQUE, is_active INTEGER NOT NULL DEFAULT 1,
        created REAL NOT NULL, updated REAL NOT NULL, online_at REAL NOT NULL DEFAULT 0,
        typing_to TEXT, typing_at REAL NOT NULL DEFAULT 0)""")
    profiles = []
    for i in range(USERS):
        token = uuid4().hex + uuid4().hex
        pid = str(uuid4())
        con.execute("INSERT INTO profiles(id,token_hash,name,username,username_key,created,updated) VALUES(?,?,?,?,?,?,?)",
                    (pid, hashlib.sha256(token.encode()).hexdigest(), f"U{i}", f"u{i}", f"u{i}", time.time(), time.time()))
        profiles.append((pid, token))
    con.commit()
    con.close()
    return profiles


def worker(profiles, results, errors):
    for _ in range(OPS_PER_WORKER):
        a, b = profiles[(i := __import__("random").randrange(len(profiles)))], profiles[(i + 1) % len(profiles)]
        start = time.perf_counter()
        try:
            r = requests.post(f"{BASE}/messages", json={
                "recipient_id": a[0], "client_id": str(uuid4()), "text": f"нагрузка {time.time()}"
            }, headers={"Authorization": f"Bearer {b[1]}"}, timeout=20)
            if r.status_code != 200:
                errors.append((r.status_code, r.text[:120]))
        except Exception as exc:
            errors.append((0, str(exc)[:120]))
        results.append(time.perf_counter() - start)


def main():
    with tempfile.TemporaryDirectory() as folder:
        db_path = Path(folder) / "load.db"
        media_root = Path(folder) / "media"
        profiles = build_db(db_path)
        env = dict(os.environ)
        env["PYTHONPATH"] = str(Path(__file__).resolve().parent)
        env["SALOM_DB"] = str(db_path)
        env["SALOM_MEDIA"] = str(media_root)
        proc = subprocess.Popen(
            [sys.executable, "-m", "uvicorn", "app:app", "--host", HOST, "--port", str(PORT), "--log-level", "warning"],
            cwd=str(Path(__file__).resolve().parent), env=env,
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        try:
            for _ in range(60):
                try:
                    if requests.get(f"{BASE}/health", timeout=2).status_code == 200:
                        break
                except requests.RequestException:
                    time.sleep(0.5)
            results: list[float] = []
            errors: list[tuple] = []
            barrier = threading.Barrier(WORKERS)
            def worker_wrapped(idx):
                barrier.wait()
                worker(profiles, results, errors)
            start_all = time.perf_counter()
            with ThreadPoolExecutor(max_workers=WORKERS) as ex:
                list(ex.map(worker_wrapped, range(WORKERS)))
            elapsed_all = time.perf_counter() - start_all
            results.sort()
            def pct(p):
                if not results:
                    return 0.0
                return results[min(len(results) - 1, int(len(results) * p))]
            total_ops = len(results)
            print(f"ops_total={total_ops} elapsed_s={elapsed_all:.2f} ops_s={total_ops / elapsed_all:.1f}")
            print(f"latency_ms p50={pct(0.5)*1000:.1f} p95={pct(0.95)*1000:.1f} p99={pct(0.99)*1000:.1f} max={results[-1]*1000:.1f}")
            print(f"errors={len(errors)} statuses={[e[0] for e in errors[:5]]}")
        finally:
            proc.terminate()
            try:
                proc.wait(timeout=5)
            except subprocess.TimeoutExpired:
                proc.kill()


if __name__ == "__main__":
    main()
