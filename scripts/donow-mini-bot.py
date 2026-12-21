#!/usr/bin/env python3
"""
DoNow mini bot: a read-only Telegram bot for querying DoNow projects and tasks.

Standard library only (Python 3.9+). Long-polls Telegram `getUpdates` and answers
commands from ONE allowed chat. Data comes from MySQL through the `mysql` client,
run either inside the MySQL container (`docker exec`) or locally.

Schema (from project-service / task-service JPA entities):
  donow_projects.projects : id (UUID varchar36), owner_id, name, description,
                            color, created_at, updated_at        -- no status column
  donow_tasks.tasks       : id (UUID varchar36), owner_id, project_id, assignee_id,
                            title, description, status, priority, due_date,
                            completed_at, created_at, updated_at
  status   = TODO | IN_PROGRESS | DONE
  priority = LOW | MEDIUM | HIGH | URGENT
  tasks.project_id -> projects.id is a logical link only (separate databases).
  A project's "status" is therefore derived from its tasks.

Config (environment variables; optional KEY=VALUE file, see .env.bot.local.example):
  BOT_TOKEN          required (falls back to TELEGRAM_BOT_TOKEN)
  ALLOWED_CHAT_ID    required (falls back to TELEGRAM_CHAT_ID)
  MYSQL_MODE         local (default) | prod | mock
  MAX_ITEMS          default 10 (1..50)
  BOT_TIMEZONE       IANA zone for displayed times, e.g. Asia/Phnom_Penh (default UTC)
  BOT_ENV_FILE       default: .env.bot.local next to this script
  See the example file for the MySQL connection options.
"""
from __future__ import annotations

import html
import http.client
import json
import logging
import os
import re
import signal
import socket
import ssl
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

LOG = logging.getLogger("donow-mini-bot")

TELEGRAM_HOST = "api.telegram.org"
POLL_TIMEOUT_S = 25          # Telegram long-poll window
HTTP_TIMEOUT_S = POLL_TIMEOUT_S + 10
SEND_TIMEOUT_S = 15
BACKOFF_S = 5
TG_MAX_CHARS = 4096
TG_SAFE_CHARS = 4000         # headroom under Telegram's limit
MAX_TITLE_CHARS = 160
MAX_DESCRIPTION_CHARS = 1500

TASK_STATUSES = ("TODO", "IN_PROGRESS", "DONE")
TASK_PRIORITIES = ("URGENT", "HIGH", "MEDIUM", "LOW")
STATUS_ALIASES = {
    "INPROGRESS": "IN_PROGRESS", "DOING": "IN_PROGRESS", "WIP": "IN_PROGRESS",
    "PROGRESS": "IN_PROGRESS", "TO_DO": "TODO", "OPEN": "ACTIVE",
    "COMPLETED": "DONE", "COMPLETE": "DONE",
}
STATUS_FILTERS = TASK_STATUSES + ("ACTIVE", "ALL")

STATUS_ICON = {"TODO": "⚪", "IN_PROGRESS": "🔵", "DONE": "✅", "NO_TASKS": "▫️"}
STATUS_LABEL = {"TODO": "To do", "IN_PROGRESS": "In progress", "DONE": "Done",
                "NO_TASKS": "No tasks yet"}
PRIORITY_ICON = {"URGENT": "🚨", "HIGH": "🔴", "MEDIUM": "🟡", "LOW": "🟢"}
PRIORITY_LABEL = {"URGENT": "Urgent", "HIGH": "High", "MEDIUM": "Medium", "LOW": "Low"}

# Order of the sections messages are grouped into.
TASK_SECTION_ORDER = ("IN_PROGRESS", "TODO", "DONE")
PROJECT_SECTION_ORDER = ("IN_PROGRESS", "TODO", "NO_TASKS", "DONE")

# Shown in Telegram's "/" command menu (registered with setMyCommands on startup).
COMMAND_MENU = (
    ("summary", "Overview: tasks by status and priority"),
    ("projects", "Projects grouped by progress"),
    ("tasks", "Open tasks grouped by status"),
    ("task", "Task details: /task <id>"),
    ("help", "Show all commands"),
)

UUID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
ID_PREFIX_RE = re.compile(r"^[0-9a-f-]{4,36}$")
IDENT_RE = re.compile(r"^[A-Za-z0-9_]{1,64}$")
CONTAINER_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9_.-]{0,127}$")


# --------------------------------------------------------------------------- config

def load_env_file(path: Path) -> bool:
    """Load KEY=VALUE lines into os.environ without overriding real env vars."""
    if not path.is_file():
        return False
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        if line.startswith("export "):
            line = line[len("export "):]
        key, value = line.split("=", 1)
        key, value = key.strip(), value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in "'\"":
            value = value[1:-1]
        if key:
            os.environ.setdefault(key, value)
    return True


def env(name: str, default: str = "", *fallbacks: str) -> str:
    for key in (name,) + fallbacks:
        value = os.environ.get(key, "").strip()
        if value:
            return value
    return default


class ConfigError(Exception):
    pass


class Config:
    def __init__(self) -> None:
        self.token = env("BOT_TOKEN", "", "TELEGRAM_BOT_TOKEN")
        self.allowed_chat_id = env("ALLOWED_CHAT_ID", "", "TELEGRAM_CHAT_ID")
        self.mode = env("MYSQL_MODE", "local").lower()
        self.client = env("MYSQL_CLIENT", "docker").lower()
        default_container = "donow-prod-mysql" if self.mode == "prod" else "donow-mysql"
        self.container = env("MYSQL_CONTAINER", default_container)
        self.mysql_user = env("MYSQL_USER", "root")
        self.mysql_password = os.environ.get("MYSQL_PASSWORD", "")
        self.mysql_host = env("MYSQL_HOST", "127.0.0.1")
        self.mysql_port = env("MYSQL_PORT", "3307")
        self.project_db = env("PROJECT_DB", "donow_projects")
        self.task_db = env("TASK_DB", "donow_tasks")
        self.docker_bin = env("DOCKER_BIN", "docker")
        self.mysql_bin = env("MYSQL_BIN", "mysql")
        self.drop_pending = env("DROP_PENDING_UPDATES", "1") not in ("0", "false", "no")
        try:
            self.query_timeout = max(1, int(env("MYSQL_TIMEOUT", "15")))
        except ValueError:
            raise ConfigError("MYSQL_TIMEOUT must be an integer (seconds)")
        try:
            self.max_items = max(1, min(50, int(env("MAX_ITEMS", "10"))))
        except ValueError:
            raise ConfigError("MAX_ITEMS must be an integer")
        tz_name = env("BOT_TIMEZONE", "UTC")
        try:
            self.timezone = ZoneInfo(tz_name)
        except (ZoneInfoNotFoundError, ValueError):
            raise ConfigError(f"BOT_TIMEZONE '{tz_name}' is not a known time zone (e.g. Asia/Phnom_Penh)")
        self._validate()

    def _validate(self) -> None:
        if not self.token or not re.match(r"^\d+:[A-Za-z0-9_-]{20,}$", self.token):
            raise ConfigError("BOT_TOKEN is missing or malformed")
        if not re.match(r"^-?\d+$", self.allowed_chat_id):
            raise ConfigError("ALLOWED_CHAT_ID is missing or not a numeric chat id")
        if self.mode not in ("local", "prod", "mock"):
            raise ConfigError("MYSQL_MODE must be local, prod or mock")
        if self.client not in ("docker", "cli"):
            raise ConfigError("MYSQL_CLIENT must be docker or cli")
        if self.mode == "prod" and self.client != "docker":
            raise ConfigError("MYSQL_MODE=prod only supports MYSQL_CLIENT=docker")
        for label, value in (("PROJECT_DB", self.project_db), ("TASK_DB", self.task_db),
                             ("MYSQL_USER", self.mysql_user)):
            if not IDENT_RE.match(value):
                raise ConfigError(f"{label} contains invalid characters")
        if not CONTAINER_RE.match(self.container):
            raise ConfigError("MYSQL_CONTAINER contains invalid characters")
        if not self.mysql_port.isdigit():
            raise ConfigError("MYSQL_PORT must be numeric")

    def describe(self) -> str:
        if self.mode == "mock":
            return "mock data"
        if self.client == "docker":
            return f"{self.mode} via docker exec {self.container}"
        return f"{self.mode} via mysql CLI {self.mysql_host}:{self.mysql_port}"


# --------------------------------------------------------------------------- data backends

class DataError(Exception):
    pass


def _unescape_batch(value: str) -> Optional[str]:
    """Undo mysql --batch escaping (\\n, \\t, \\0, \\\\); 'NULL' becomes None."""
    if value == "NULL":
        return None
    return re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t", "0": "\0"}.get(m.group(1), m.group(1)), value)


def _sql_str(value: str) -> str:
    """Quote an ALREADY-WHITELISTED value. Only [A-Z0-9_-] is ever passed in."""
    if not re.match(r"^[A-Za-z0-9_-]*$", value):
        raise ValueError("refusing to embed unvalidated value in SQL")
    return f"'{value}'"


class MySQLBackend:
    """Runs read-only SELECTs through the mysql CLI, inside a READ ONLY transaction."""

    def __init__(self, cfg: Config) -> None:
        self.cfg = cfg
        self.p = f"`{cfg.project_db}`.`projects`"
        self.t = f"`{cfg.task_db}`.`tasks`"

    def _command(self) -> Tuple[List[str], Dict[str, str]]:
        cfg = self.cfg
        child_env = dict(os.environ)
        if cfg.client == "docker":
            cmd = [cfg.docker_bin, "exec", "-i"]
            if cfg.mysql_password:
                # "-e NAME" (no value) forwards it from our env: password stays out of argv.
                child_env["MYSQL_PWD"] = cfg.mysql_password
                cmd += ["-e", "MYSQL_PWD"]
            # Without MYSQL_PASSWORD, reuse the container's own MYSQL_ROOT_PASSWORD.
            script = 'MYSQL_PWD="${MYSQL_PWD:-$MYSQL_ROOT_PASSWORD}" exec mysql "$@"'
            cmd += [cfg.container, "sh", "-c", script, "sh"]
        else:
            child_env["MYSQL_PWD"] = cfg.mysql_password
            cmd = [cfg.mysql_bin, "-h", cfg.mysql_host, "-P", cfg.mysql_port, "--protocol=TCP"]
        cmd += ["-u", cfg.mysql_user, "--batch", "--default-character-set=utf8mb4",
                "--connect-timeout=5"]
        return cmd, child_env

    def query(self, sql: str) -> List[Dict[str, Optional[str]]]:
        stripped = sql.strip()
        if not stripped.upper().startswith("SELECT") or ";" in stripped:
            raise DataError("only single SELECT statements are allowed")
        script = ("SET SESSION TRANSACTION READ ONLY;\nSTART TRANSACTION READ ONLY;\n"
                  f"{stripped};\nROLLBACK;\n")
        cmd, child_env = self._command()
        try:
            proc = subprocess.run(cmd, input=script, capture_output=True, env=child_env,
                                  timeout=self.cfg.query_timeout, encoding="utf-8",
                                  errors="replace")
        except FileNotFoundError:
            raise DataError(f"'{cmd[0]}' not found on PATH")
        except subprocess.TimeoutExpired:
            raise DataError(f"query timed out after {self.cfg.query_timeout}s")
        if proc.returncode != 0:
            errors = [ln for ln in proc.stderr.splitlines()
                      if ln.strip() and "[Warning]" not in ln]
            raise DataError((errors[0] if errors else f"mysql exited with {proc.returncode}")[:300])
        lines = proc.stdout.splitlines()
        if not lines:
            return []
        header = lines[0].split("\t")
        return [dict(zip(header, (_unescape_batch(v) for v in ln.split("\t")))) for ln in lines[1:]]

    def ping(self) -> None:
        self.query("SELECT 1 AS ok")

    def list_projects(self, limit: int) -> List[Dict[str, Any]]:
        rows = self.query(f"""
            SELECT p.id, p.name, p.updated_at,
                   COUNT(t.id) AS total,
                   COALESCE(SUM(t.status = 'DONE'), 0) AS done,
                   COALESCE(SUM(t.status = 'IN_PROGRESS'), 0) AS in_progress
            FROM {self.p} p
            LEFT JOIN {self.t} t ON t.project_id = p.id
            GROUP BY p.id, p.name, p.updated_at
            ORDER BY p.updated_at DESC
            LIMIT {int(limit)}""")
        for r in rows:
            for k in ("total", "done", "in_progress"):
                r[k] = int(r[k] or 0)
        return rows

    def list_tasks(self, status: str, limit: int) -> List[Dict[str, Any]]:
        if status == "ACTIVE":
            where = "WHERE t.status <> 'DONE'"
        elif status == "ALL":
            where = ""
        elif status in TASK_STATUSES:
            where = f"WHERE t.status = {_sql_str(status)}"
        else:
            raise DataError("invalid status filter")
        return self.query(f"""
            SELECT t.id, t.title, t.status, t.priority, t.due_date, t.updated_at
            FROM {self.t} t {where}
            ORDER BY t.updated_at DESC
            LIMIT {int(limit)}""")

    def summary(self) -> Dict[str, Any]:
        rows = self.query(f"""
            SELECT 'projects' AS kind, 'ALL' AS k, COUNT(*) AS n FROM {self.p}
            UNION ALL
            SELECT 'status', status, COUNT(*) FROM {self.t} GROUP BY status
            UNION ALL
            SELECT 'priority', priority, COUNT(*) FROM {self.t} WHERE status <> 'DONE' GROUP BY priority
            UNION ALL
            SELECT 'overdue', 'ALL', COUNT(*) FROM {self.t}
              WHERE status <> 'DONE' AND due_date IS NOT NULL AND due_date < UTC_TIMESTAMP()""")
        out: Dict[str, Any] = {"projects": 0, "overdue": 0, "status": {}, "priority": {}}
        for r in rows:
            n = int(r["n"] or 0)
            if r["kind"] in ("projects", "overdue"):
                out[r["kind"]] = n
            else:
                out[r["kind"]][r["k"]] = n
        return out

    def find_tasks(self, id_or_prefix: str) -> List[Dict[str, Any]]:
        # id_or_prefix is validated against [0-9a-f-] before it reaches here.
        if UUID_RE.match(id_or_prefix):
            cond = f"t.id = {_sql_str(id_or_prefix)}"
        else:
            cond = f"t.id LIKE {_sql_str(id_or_prefix)[:-1]}%'"
        return self.query(f"""
            SELECT t.id, t.title, t.description, t.status, t.priority, t.project_id,
                   p.name AS project_name, t.assignee_id, t.due_date, t.completed_at,
                   t.created_at, t.updated_at
            FROM {self.t} t
            LEFT JOIN {self.p} p ON p.id = t.project_id
            WHERE {cond}
            ORDER BY t.updated_at DESC
            LIMIT 6""")

    def project_view(self, id_or_prefix: str, limit: int) -> List[Dict[str, Any]]:
        """Matching projects with their tasks, one row per task (task columns NULL if none).

        total/done/overdue are window counts over ALL of a project's tasks, so they
        stay correct when the task rows are cut by LIMIT.
        """
        if UUID_RE.match(id_or_prefix):
            cond = f"p.id = {_sql_str(id_or_prefix)}"
        else:
            cond = f"p.id LIKE {_sql_str(id_or_prefix)[:-1]}%'"
        rows = self.query(f"""
            SELECT p.id AS project_id, p.name AS project_name, p.description AS project_description,
                   p.updated_at AS project_updated_at,
                   t.id, t.title, t.status, t.priority, t.due_date, t.updated_at,
                   COUNT(t.id) OVER w AS total,
                   COALESCE(SUM(t.status = 'DONE') OVER w, 0) AS done,
                   COALESCE(SUM(t.status <> 'DONE' AND t.due_date < UTC_TIMESTAMP()) OVER w, 0) AS overdue
            FROM {self.p} p
            LEFT JOIN {self.t} t ON t.project_id = p.id
            WHERE {cond}
            WINDOW w AS (PARTITION BY p.id)
            ORDER BY p.updated_at DESC, FIELD(t.status, 'IN_PROGRESS', 'TODO', 'DONE'), t.updated_at DESC
            LIMIT {int(limit)}""")
        for r in rows:
            for k in ("total", "done", "overdue"):
                r[k] = int(r[k] or 0)
        return rows


class MockBackend:
    """In-memory sample data, so Telegram commands can be tested without MySQL."""

    PROJECTS = [
        {"id": "3f2a9c10-1b2c-4d5e-8f90-a1b2c3d4e5f6", "name": "Website relaunch", "updated_at": "2026-12-20 09:15:00"},
        {"id": "7b1e4d22-9a8b-4c7d-a6e5-f4d3c2b1a098", "name": "Mobile app MVP", "updated_at": "2026-12-19 17:40:00"},
        {"id": "c0ffee00-1234-4abc-9def-0123456789ab", "name": "Infra hardening", "updated_at": "2026-12-18 08:05:00"},
    ]
    TASKS = [
        {"id": "a1b2c3d4-0001-4000-8000-000000000001", "project_id": PROJECTS[0]["id"], "title": "Design new landing hero",
         "status": "DONE", "priority": "HIGH", "due_date": "2026-12-15 00:00:00", "completed_at": "2026-12-14 16:20:00",
         "description": "Hero section with animated flow lines."},
        {"id": "a1c7e902-0002-4000-8000-000000000002", "project_id": PROJECTS[0]["id"], "title": "Fix mobile nav overflow",
         "status": "IN_PROGRESS", "priority": "URGENT", "due_date": "2026-12-20 00:00:00", "completed_at": None,
         "description": "Menu overflows on screens < 360px."},
        {"id": "b5e6f7a8-0003-4000-8000-000000000003", "project_id": PROJECTS[1]["id"], "title": "Push notifications spike",
         "status": "TODO", "priority": "MEDIUM", "due_date": None, "completed_at": None, "description": None},
        {"id": "b84d2c15-0004-4000-8000-000000000004", "project_id": PROJECTS[1]["id"], "title": "Offline task cache",
         "status": "TODO", "priority": "LOW", "due_date": "2027-01-10 00:00:00", "completed_at": None,
         "description": "IndexedDB cache for tasks."},
        {"id": "c9d0e1f2-0005-4000-8000-000000000005", "project_id": PROJECTS[2]["id"], "title": "Rotate JWT secret",
         "status": "IN_PROGRESS", "priority": "HIGH", "due_date": "2026-12-28 00:00:00", "completed_at": None,
         "description": "Rotate and redeploy all services."},
        {"id": "d3e4f5a6-0006-4000-8000-000000000006", "project_id": None, "title": "Write release notes",
         "status": "TODO", "priority": "MEDIUM", "due_date": None, "completed_at": None, "description": None},
    ]

    def __init__(self) -> None:
        for i, t in enumerate(self.TASKS):
            t.setdefault("assignee_id", None)
            t.setdefault("created_at", "2026-12-01 10:00:00")
            t.setdefault("updated_at", f"2026-12-{20 - i:02d} 12:00:00")

    def ping(self) -> None:
        return None

    def list_projects(self, limit: int) -> List[Dict[str, Any]]:
        rows = []
        for p in sorted(self.PROJECTS, key=lambda x: x["updated_at"], reverse=True)[:limit]:
            tasks = [t for t in self.TASKS if t["project_id"] == p["id"]]
            rows.append(dict(p, total=len(tasks),
                             done=sum(t["status"] == "DONE" for t in tasks),
                             in_progress=sum(t["status"] == "IN_PROGRESS" for t in tasks)))
        return rows

    def list_tasks(self, status: str, limit: int) -> List[Dict[str, Any]]:
        tasks = self.TASKS
        if status == "ACTIVE":
            tasks = [t for t in tasks if t["status"] != "DONE"]
        elif status in TASK_STATUSES:
            tasks = [t for t in tasks if t["status"] == status]
        return sorted(tasks, key=lambda x: x["updated_at"], reverse=True)[:limit]

    def summary(self) -> Dict[str, Any]:
        out: Dict[str, Any] = {"projects": len(self.PROJECTS), "status": {}, "priority": {},
                               "overdue": 0}
        now = time.strftime("%Y-%m-%d %H:%M:%S", time.gmtime())
        for t in self.TASKS:
            out["status"][t["status"]] = out["status"].get(t["status"], 0) + 1
            if t["status"] != "DONE":
                out["priority"][t["priority"]] = out["priority"].get(t["priority"], 0) + 1
                if t["due_date"] and t["due_date"] < now:
                    out["overdue"] += 1
        return out

    def find_tasks(self, id_or_prefix: str) -> List[Dict[str, Any]]:
        names = {p["id"]: p["name"] for p in self.PROJECTS}
        return [dict(t, project_name=names.get(t["project_id"]))
                for t in self.TASKS if t["id"].startswith(id_or_prefix)][:6]

    def project_view(self, id_or_prefix: str, limit: int) -> List[Dict[str, Any]]:
        now = time.strftime("%Y-%m-%d %H:%M:%S", time.gmtime())
        rows: List[Dict[str, Any]] = []
        for p in self.PROJECTS:
            if not p["id"].startswith(id_or_prefix):
                continue
            tasks = [t for t in self.TASKS if t["project_id"] == p["id"]]
            counts = {"total": len(tasks), "done": sum(t["status"] == "DONE" for t in tasks),
                      "overdue": sum(t["status"] != "DONE" and bool(t["due_date"]) and t["due_date"] < now
                                     for t in tasks)}
            base = {"project_id": p["id"], "project_name": p["name"], "project_description": None,
                    "project_updated_at": p["updated_at"], **counts}
            rows += [dict(base, **t) for t in tasks] or [dict(base, id=None)]
        return rows[:limit]


# --------------------------------------------------------------------------- formatting
#
# Replies use Telegram's HTML parse mode. Every line built below is self-contained
# (its tags open and close on that line), so a message can be cut at any line
# without breaking the markup. All database text goes through esc().

DISPLAY_TZ: Any = timezone.utc   # set from BOT_TIMEZONE in main()

Keyboard = List[List[Dict[str, str]]]
Reply = Tuple[str, Optional[Keyboard]]

TASK_LINK_RE = re.compile(r"^(t|p)_([0-9a-f]{4,36})$")   # tappable /t_<id> and /p_<id>


def esc(value: Any) -> str:
    return html.escape("" if value is None else str(value), quote=False)


def clip(value: Optional[str], limit: int) -> str:
    text = " ".join((value or "").split())
    return text if len(text) <= limit else text[: limit - 1].rstrip() + "…"


def short_id(value: Optional[str]) -> str:
    return (value or "-")[:8]


def code(value: Optional[str]) -> str:
    """Monospace: Telegram copies it on tap."""
    return f"<code>{esc(value or '-')}</code>"


def task_link(task_id: Optional[str]) -> str:
    """A command Telegram turns into a link: tapping it opens the task."""
    return f"/t_{short_id(task_id)}" if task_id else "—"


def project_link(project_id: Optional[str]) -> str:
    return f"/p_{short_id(project_id)}" if project_id else "—"


def parse_ts(value: Optional[str]) -> Optional[datetime]:
    if not value:
        return None
    for fmt, size in (("%Y-%m-%d %H:%M:%S", 19), ("%Y-%m-%d", 10)):
        try:
            return datetime.strptime(value[:size], fmt)
        except ValueError:
            continue
    return None


def utc_now() -> datetime:
    return datetime.now(timezone.utc).replace(tzinfo=None)   # DB timestamps are naive UTC


def local(ts: datetime) -> datetime:
    return ts.replace(tzinfo=timezone.utc).astimezone(DISPLAY_TZ)


def fmt_day(value: Optional[str]) -> str:
    ts = parse_ts(value)
    if ts is None:
        return esc(value) if value else "—"
    day = local(ts)
    today = datetime.now(DISPLAY_TZ).date()
    if day.date() == today:
        return "today"
    if (day.date() - today).days == 1:
        return "tomorrow"
    return day.strftime("%d %b") if day.year == today.year else day.strftime("%d %b %Y")


def fmt_datetime(value: Optional[str]) -> str:
    ts = parse_ts(value)
    if ts is None:
        return esc(value) if value else "—"
    return local(ts).strftime("%d %b %Y, %H:%M %Z")


def as_of(hint: str = "") -> str:
    """Footer: an optional hint plus how fresh the data is (also makes Refresh visibly update)."""
    stamp = f"as of {datetime.now(DISPLAY_TZ).strftime('%H:%M:%S %Z')}"
    return f"<i>{hint} · {stamp}</i>" if hint else f"<i>{stamp}</i>"


def is_overdue(task: Dict[str, Any]) -> bool:
    due = parse_ts(task.get("due_date"))
    return due is not None and task.get("status") != "DONE" and due < utc_now()


def due_label(task: Dict[str, Any]) -> str:
    if not task.get("due_date"):
        return ""
    if is_overdue(task):
        return f"⚠️ overdue since {fmt_day(task['due_date'])}"
    return f"due {fmt_day(task['due_date'])}"


def status_text(status: Optional[str]) -> str:
    return f"{STATUS_ICON.get(status or '', '•')} {STATUS_LABEL.get(status or '', esc(status))}"


def priority_text(priority: Optional[str]) -> str:
    return f"{PRIORITY_ICON.get(priority or '', '•')} {PRIORITY_LABEL.get(priority or '', esc(priority))}"


def progress_bar(done: int, total: int, width: int = 10) -> str:
    filled = round(width * done / total) if total else 0
    return "▰" * filled + "▱" * (width - filled)


def progress_line(done: int, total: int) -> str:
    return f"{progress_bar(done, total)} {round(100 * done / total)}% · {done}/{total} done"


def project_state(p: Dict[str, Any]) -> str:
    if p["total"] == 0:
        return "NO_TASKS"
    if p["done"] == p["total"]:
        return "DONE"
    if p["in_progress"] or p["done"]:
        return "IN_PROGRESS"
    return "TODO"


def priority_rank(task: Dict[str, Any]) -> int:
    try:
        return TASK_PRIORITIES.index(task.get("priority") or "")
    except ValueError:
        return len(TASK_PRIORITIES)


def section_header(state: str, count: int) -> str:
    if state not in STATUS_LABEL:
        return f"• <b>{esc(state)}</b> · {count}"
    return f"{STATUS_ICON[state]} <b>{STATUS_LABEL[state]}</b> · {count}"


def task_lines(tasks: List[Dict[str, Any]], show_sections: bool = True) -> List[str]:
    """Tasks grouped by status, most urgent first, each with a tappable link."""
    groups: Dict[str, List[Dict[str, Any]]] = {}
    for t in tasks:
        groups.setdefault(t["status"], []).append(t)
    lines: List[str] = []
    for state in TASK_SECTION_ORDER + tuple(sorted(set(groups) - set(TASK_SECTION_ORDER))):
        group = groups.get(state)
        if not group:
            continue
        group.sort(key=lambda t: (priority_rank(t), t.get("due_date") or "9999"))
        lines.append("")
        if show_sections:
            lines.append(section_header(state, len(group)))
        for t in group:
            meta = [task_link(t["id"]), PRIORITY_LABEL.get(t["priority"], esc(t["priority"]))]
            if state != "DONE" and t.get("due_date"):
                meta.append(due_label(t))
            lines.append(f"{PRIORITY_ICON.get(t['priority'], '•')} {esc(clip(t['title'], MAX_TITLE_CHARS))}")
            lines.append(f"   {' · '.join(meta)}")
    return lines


def utf16_len(text: str) -> int:
    return len(text.encode("utf-16-le")) // 2   # Telegram counts UTF-16 code units


def fit_lines(lines: List[str], footer: Optional[str] = None, limit: int = TG_SAFE_CHARS) -> str:
    """Join lines, dropping whole lines (never half a tag) once the limit is near.

    The footer is always kept, after a blank line.
    """
    out: List[str] = []
    used = 0
    budget = limit - 80 - (utf16_len(footer) if footer else 0)   # room for the cut-off note
    for line in lines:
        size = utf16_len(line) + 1
        if used + size > budget:
            out.append("<i>… cut to fit Telegram's message limit, try a narrower filter</i>")
            break
        out.append(line)
        used += size
    if footer:
        out += ["", footer]
    return "\n".join(out).strip()


def html_to_plain(text: str) -> str:
    return html.unescape(re.sub(r"<[^>]+>", "", text))


# ---- inline keyboards

def button(text: str, data: str) -> Dict[str, str]:
    return {"text": text, "callback_data": data}   # callback_data: at most 64 bytes


TASK_FILTER_BUTTONS = (("Open", "ACTIVE"), ("To do", "TODO"), ("Doing", "IN_PROGRESS"),
                       ("Done", "DONE"), ("All", "ALL"))


def nav_row(refresh: str, *exclude: str) -> List[Dict[str, str]]:
    row = [button("🔄 Refresh", refresh)]
    for key, label, data in (("summary", "📊 Summary", "summary"),
                             ("projects", "📁 Projects", "projects"),
                             ("tasks", "🗂 Tasks", "tasks:ACTIVE")):
        if key not in exclude:
            row.append(button(label, data))
    return row


def tasks_keyboard(current: str) -> Keyboard:
    filters = [button(("✓ " if value == current else "") + label, f"tasks:{value}")
               for label, value in TASK_FILTER_BUTTONS]
    return [filters, nav_row(f"tasks:{current}", "tasks")]


def help_text(cfg: Config) -> str:
    return "\n".join([
        "🤖 <b>DoNow bot</b> · read-only",
        "",
        "<b>Overview</b>",
        "/summary — tasks by status and priority",
        "/projects — projects grouped by progress",
        "",
        "<b>Tasks</b>",
        "/tasks — open tasks, grouped by status",
        "/tasks <code>todo</code> | <code>doing</code> | <code>done</code> | <code>all</code> — filter",
        "/task <code>&lt;id&gt;</code> — details (the first 8 characters are enough)",
        "",
        "💡 Tap any /t_… or /p_… link in a list to open that task or project.",
        "",
        f"<i>Source: {esc(cfg.describe())} · up to {cfg.max_items} items per list"
        f" · times in {esc(datetime.now(DISPLAY_TZ).strftime('%Z'))}</i>",
    ])


HELP_KEYBOARD: Keyboard = [[button("📊 Summary", "summary"), button("📁 Projects", "projects"),
                            button("🗂 Open tasks", "tasks:ACTIVE")]]


# --------------------------------------------------------------------------- Telegram HTTP

class TelegramError(Exception):
    def __init__(self, code: int, description: str, retry_after: int = 0) -> None:
        super().__init__(f"{code}: {description}")
        self.code = code
        self.description = description
        self.retry_after = retry_after


def _connect_ipv4_first(address: Tuple[str, int], timeout: Any = None,
                        source_address: Any = None, **_: Any) -> socket.socket:
    """Like socket.create_connection, but tries IPv4 first.

    Hosts with a half-working IPv6 route (common on WSL2 and some VPS networks)
    otherwise stall on the AAAA address before falling back.
    """
    host, port = address
    infos = socket.getaddrinfo(host, port, 0, socket.SOCK_STREAM)
    infos.sort(key=lambda info: info[0] != socket.AF_INET)
    last_error: Optional[OSError] = None
    for family, sock_type, proto, _, sockaddr in infos:
        sock = socket.socket(family, sock_type, proto)
        try:
            if timeout is not None and timeout is not socket._GLOBAL_DEFAULT_TIMEOUT:  # type: ignore[attr-defined]
                sock.settimeout(timeout)
            if source_address:
                sock.bind(source_address)
            sock.connect(sockaddr)
            return sock
        except OSError as exc:
            last_error = exc
            sock.close()
    raise last_error or OSError(f"could not resolve {host}")


class TelegramClient:
    """Bot API client on ONE persistent keep-alive HTTPS connection.

    urllib opened a new TCP + TLS connection for every call (about 1 s each);
    reusing the connection brings each call down to one round trip.
    Use one client per thread: http.client connections are not thread-safe.
    """

    MAX_RETRY_AFTER_S = 30

    def __init__(self, token: str, timeout: float) -> None:
        self._path_prefix = f"/bot{token}/"
        self._timeout = timeout
        self._ssl = ssl.create_default_context()
        self._conn: Optional[http.client.HTTPSConnection] = None
        self._proxy = self._https_proxy()

    @staticmethod
    def _https_proxy() -> Optional[Tuple[str, int]]:
        proxy = urllib.request.getproxies().get("https")
        if not proxy or urllib.request.proxy_bypass(TELEGRAM_HOST):
            return None
        parsed = urllib.parse.urlsplit(proxy if "://" in proxy else f"http://{proxy}")
        return (parsed.hostname, parsed.port or 8080) if parsed.hostname else None

    def _open(self) -> http.client.HTTPSConnection:
        if self._proxy:
            conn = http.client.HTTPSConnection(self._proxy[0], self._proxy[1],
                                               timeout=self._timeout, context=self._ssl)
            conn.set_tunnel(TELEGRAM_HOST, 443)
        else:
            conn = http.client.HTTPSConnection(TELEGRAM_HOST, 443, timeout=self._timeout,
                                               context=self._ssl)
        conn._create_connection = _connect_ipv4_first  # type: ignore[attr-defined]
        return conn

    def close(self) -> None:
        if self._conn is not None:
            self._conn.close()
            self._conn = None

    def _post(self, method: str, body: bytes) -> Tuple[int, bytes]:
        headers = {"Content-Type": "application/json", "Connection": "keep-alive"}
        for attempt in (1, 2):
            reused = self._conn is not None
            if self._conn is None:
                self._conn = self._open()
            try:
                self._conn.request("POST", self._path_prefix + method, body=body, headers=headers)
                resp = self._conn.getresponse()
                raw = resp.read()
                if resp.will_close:
                    self.close()
                return resp.status, raw
            except (http.client.HTTPException, OSError):
                self.close()
                # A kept-alive socket the server already closed fails on first use:
                # retry once on a fresh connection. Fresh-connection errors propagate.
                if not reused or attempt == 2:
                    raise
        raise OSError("unreachable")

    def call(self, method: str, params: Dict[str, Any]) -> Any:
        body = json.dumps(params).encode("utf-8")
        for attempt in (1, 2):
            status, raw = self._post(method, body)
            try:
                data = json.loads(raw.decode("utf-8"))
            except ValueError:
                raise TelegramError(status, f"HTTP {status}")
            if data.get("ok"):
                return data.get("result")
            error = TelegramError(data.get("error_code", status), data.get("description", "unknown error"),
                                  int((data.get("parameters") or {}).get("retry_after") or 0))
            # 429 Too Many Requests: wait as told, once, instead of dropping the reply.
            if error.code == 429 and attempt == 1 and 0 < error.retry_after <= self.MAX_RETRY_AFTER_S:
                LOG.warning("Telegram rate limit on %s, retrying in %ss", method, error.retry_after)
                time.sleep(error.retry_after)
                continue
            raise error
        raise TelegramError(429, "rate limited")


# --------------------------------------------------------------------------- commands

class Bot:
    def __init__(self, cfg: Config, backend: Any) -> None:
        self.cfg = cfg
        self.backend = backend
        self.username = ""
        self.offset: Optional[int] = None
        self.poller = TelegramClient(cfg.token, HTTP_TIMEOUT_S)   # long-poll connection
        self.sender = TelegramClient(cfg.token, SEND_TIMEOUT_S)   # replies, kept warm

    # ---- output

    def _deliver(self, method: str, params: Dict[str, Any], text: str,
                 keyboard: Optional[Keyboard]) -> None:
        params = dict(params, text=text, parse_mode="HTML", link_preview_options={"is_disabled": True})
        if keyboard:
            params["reply_markup"] = {"inline_keyboard": keyboard}
        try:
            self.sender.call(method, params)
        except TelegramError as exc:
            if exc.code != 400 or "parse" not in exc.description.lower():
                raise
            # A formatting bug should never cost the reply: resend as plain text.
            LOG.warning("HTML rejected by Telegram (%s), sending plain text", exc.description)
            params.pop("parse_mode")
            params["text"] = html_to_plain(text)
            self.sender.call(method, params)

    def send(self, chat_id: int, text: str, keyboard: Optional[Keyboard] = None) -> None:
        self._deliver("sendMessage", {"chat_id": chat_id}, text, keyboard)

    def edit(self, chat_id: int, message_id: int, text: str, keyboard: Optional[Keyboard]) -> None:
        """Update a message in place (button taps), so the chat doesn't fill with copies."""
        try:
            self._deliver("editMessageText", {"chat_id": chat_id, "message_id": message_id}, text, keyboard)
        except TelegramError as exc:
            description = exc.description.lower()
            if exc.code == 400 and "not modified" in description:
                return
            if exc.code == 400 and ("can't be edited" in description or "not found" in description):
                self.send(chat_id, text, keyboard)   # too old or deleted: post a fresh one
                return
            raise

    def typing(self, chat_id: int) -> None:
        try:
            self.sender.call("sendChatAction", {"chat_id": chat_id, "action": "typing"})
        except (TelegramError, http.client.HTTPException, OSError) as exc:
            LOG.debug("sendChatAction failed: %s", exc)

    def answer_callback(self, callback_id: str, text: str = "") -> None:
        params: Dict[str, Any] = {"callback_query_id": callback_id}
        if text:
            params["text"] = text
        try:
            self.sender.call("answerCallbackQuery", params)
        except (TelegramError, http.client.HTTPException, OSError) as exc:
            LOG.debug("answerCallbackQuery failed: %s", exc)

    # ---- handlers (each returns text + optional buttons)

    def cmd_projects(self, args: List[str]) -> Reply:
        rows = self.backend.list_projects(self.cfg.max_items)
        if not rows:
            return "📁 <b>Projects</b>\n\nNo projects yet.", [nav_row("projects", "projects")]
        groups: Dict[str, List[Dict[str, Any]]] = {}
        for p in rows:
            groups.setdefault(project_state(p), []).append(p)

        lines = [f"📁 <b>Projects</b> · {len(rows)} most recently updated"]
        for state in PROJECT_SECTION_ORDER:
            projects = groups.get(state)
            if not projects:
                continue
            lines += ["", section_header(state, len(projects))]
            for p in projects:
                lines.append(f"• <b>{esc(clip(p['name'], MAX_TITLE_CHARS))}</b> · {project_link(p['id'])}")
                detail = progress_line(p["done"], p["total"]) + " · " if p["total"] else ""
                lines.append(f"   {detail}updated {fmt_day(p['updated_at'])}")
        return fit_lines(lines, as_of("Tap a /p_… link for its tasks")), [nav_row("projects", "projects")]

    def cmd_project(self, args: List[str]) -> Reply:
        if len(args) != 1:
            return "Usage: /project <code>&lt;id&gt;</code>, or tap a /p_… link in /projects", None
        key = args[0].strip().lower()
        if not ID_PREFIX_RE.match(key):
            return ("⚠️ Send the full project ID or at least its first 4 characters, "
                    "e.g. /project <code>3f2a9c10</code>"), None
        rows = self.backend.project_view(key, max(self.cfg.max_items * 3, 30))
        if not rows:
            return f"🔍 No project found for {code(key)}.", [nav_row("projects", "projects")[1:]]
        projects = list(dict.fromkeys(r["project_id"] for r in rows))
        if len(projects) > 1:
            names = {r["project_id"]: r["project_name"] for r in rows}
            lines = [f"🔍 {code(key)} matches several projects:", ""]
            lines += [f"• <b>{esc(clip(names[pid], MAX_TITLE_CHARS))}</b> · {project_link(pid)}"
                      for pid in projects[:5]]
            return fit_lines(lines), None

        head = rows[0]
        tasks = [r for r in rows if r.get("id")]
        lines = [f"📁 <b>{esc(clip(head['project_name'], MAX_TITLE_CHARS))}</b>", code(head["project_id"])]
        if head["total"]:
            summary = progress_line(head["done"], head["total"])
            if head["overdue"]:
                summary += f" · ⚠️ {head['overdue']} overdue"
            lines += ["", summary]
            lines += task_lines(tasks)
        else:
            lines += ["", "No tasks in this project yet."]
        hint = f"Showing {len(tasks)} of {head['total']} tasks" if len(tasks) < head["total"] else ""
        keyboard = [[button("🔄 Refresh", f"project:{head['project_id']}"),
                     button("📁 All projects", "projects")]]
        return fit_lines(lines, as_of(hint)), keyboard

    def cmd_tasks(self, args: List[str]) -> Reply:
        status = "ACTIVE"
        if args:
            raw = args[0].upper().replace("-", "_")
            status = STATUS_ALIASES.get(raw, raw)
            if not re.match(r"^[A-Z_]{1,20}$", raw) or status not in STATUS_FILTERS:
                return ("⚠️ Unknown filter. Use /tasks with one of: <code>todo</code>, "
                        "<code>doing</code>, <code>done</code>, <code>all</code>."), tasks_keyboard("ACTIVE")
        rows = self.backend.list_tasks(status, self.cfg.max_items)
        title = {"ACTIVE": "Open tasks", "ALL": "All tasks"}.get(status) or f"{STATUS_LABEL[status]} tasks"
        if not rows:
            empty = "Nothing open, all caught up 🎉" if status == "ACTIVE" else "Nothing here."
            return f"🗂 <b>{title}</b>\n\n{empty}\n\n{as_of()}", tasks_keyboard(status)

        overdue = sum(is_overdue(t) for t in rows)
        head = f"🗂 <b>{title}</b> · {len(rows)} most recently updated"
        lines = [head + (f" · ⚠️ {overdue} overdue" if overdue else "")]
        lines += task_lines(rows, show_sections=status not in TASK_STATUSES)
        return fit_lines(lines, as_of("Tap a /t_… link for details")), tasks_keyboard(status)

    def cmd_summary(self, args: List[str]) -> Reply:
        s = self.backend.summary()
        total = sum(s["status"].values())
        open_tasks = total - s["status"].get("DONE", 0)
        done_pct = round(100 * s["status"].get("DONE", 0) / total) if total else 0
        lines = [
            "📊 <b>DoNow summary</b>",
            "",
            f"📁 Projects: <b>{s['projects']}</b>",
            f"🗂 Tasks: <b>{total}</b> · {open_tasks} open · {done_pct}% done",
        ]
        if total:
            lines.append(progress_bar(s["status"].get("DONE", 0), total))
        lines += ["", "<b>By status</b>"]
        lines += [f"{status_text(st)}: {s['status'].get(st, 0)}" for st in TASK_SECTION_ORDER]
        lines += ["", "<b>Open tasks by priority</b>"]
        lines += [f"{priority_text(pr)}: {s['priority'].get(pr, 0)}" for pr in TASK_PRIORITIES]
        lines += ["", f"⏰ Overdue: <b>{s['overdue']}</b>" if s["overdue"] else "⏰ Overdue: none 🎉"]
        return fit_lines(lines, as_of()), [nav_row("summary", "summary")]

    def cmd_task(self, args: List[str]) -> Reply:
        if len(args) != 1:
            return "Usage: /task <code>&lt;id&gt;</code>, or tap a /t_… link in /tasks", None
        key = args[0].strip().lower()
        if not ID_PREFIX_RE.match(key):
            return ("⚠️ Send the full task ID or at least its first 4 characters, "
                    "e.g. /task <code>a1b2c3d4</code>"), None
        rows = self.backend.find_tasks(key)
        if not rows:
            return f"🔍 No task found for {code(key)}.", [[button("🗂 Open tasks", "tasks:ACTIVE")]]
        if len(rows) > 1:
            lines = [f"🔍 {code(key)} matches several tasks:", ""]
            for r in rows[:5]:
                lines += [f"• {esc(clip(r['title'], MAX_TITLE_CHARS))}", f"   {code(r['id'])}"]
            lines += ["", "<i>Tap an ID to copy it, then send /task with it</i>"]
            return fit_lines(lines), None

        t = rows[0]
        if t.get("project_id"):
            name = esc(clip(t.get("project_name"), MAX_TITLE_CHARS)) if t.get("project_name") else "unknown"
            project = f"{name} · {project_link(t['project_id'])}"
        else:
            project = "—"
        assignee = code(short_id(t["assignee_id"])) if t.get("assignee_id") else "unassigned"
        due = fmt_datetime(t.get("due_date")) if t.get("due_date") else "—"
        if is_overdue(t):
            due += " ⚠️ overdue"

        lines = [
            f"📝 <b>{esc(clip(t['title'], MAX_TITLE_CHARS))}</b>",
            code(t["id"]),
            "",
            f"<b>Status:</b> {status_text(t['status'])}",
            f"<b>Priority:</b> {priority_text(t['priority'])}",
            f"<b>Project:</b> {project}",
            f"<b>Assignee:</b> {assignee}",
            "",
            f"<b>Due:</b> {due}",
        ]
        if t.get("completed_at"):
            lines.append(f"<b>Completed:</b> {fmt_datetime(t['completed_at'])}")
        lines += [f"<b>Created:</b> {fmt_datetime(t.get('created_at'))}",
                  f"<b>Updated:</b> {fmt_datetime(t.get('updated_at'))}"]
        description = (t.get("description") or "").strip()
        if description:
            if len(description) > MAX_DESCRIPTION_CHARS:
                description = description[: MAX_DESCRIPTION_CHARS - 1].rstrip() + "…"
            lines += ["", f"<blockquote>{esc(description)}</blockquote>"]
        row = [button("🔄 Refresh", f"task:{t['id']}")]
        if t.get("project_id"):
            row.append(button("📁 Project", f"project:{t['project_id']}"))
        row.append(button("🗂 Open tasks", "tasks:ACTIVE"))
        return fit_lines(lines, as_of()), [row]

    def cmd_help(self, args: List[str]) -> Reply:
        return help_text(self.cfg), HELP_KEYBOARD

    COMMANDS = {
        "start": "cmd_help", "help": "cmd_help",
        "projects": "cmd_projects", "project": "cmd_project",
        "tasks": "cmd_tasks", "task": "cmd_task",
        "summary": "cmd_summary",
    }
    NEEDS_DATA = {"cmd_projects", "cmd_project", "cmd_tasks", "cmd_task", "cmd_summary"}

    def run_command(self, name: str, args: List[str]) -> Reply:
        try:
            return getattr(self, self.COMMANDS[name])(args)
        except DataError as exc:
            LOG.error("Data error on /%s: %s", name, exc)
            return (f"⚠️ <b>Database query failed</b>\n<code>{esc(exc)}</code>",
                    [[button("🔄 Try again", f"{name}:{args[0]}" if args else name)]])
        except Exception:
            LOG.exception("Unexpected error on /%s", name)
            return "⚠️ Unexpected error, check the bot log.", None

    # ---- updates

    def handle_update(self, update: Dict[str, Any]) -> None:
        if "callback_query" in update:
            self.handle_callback(update["callback_query"])
        elif "message" in update:
            self.handle_message(update["message"])

    def handle_message(self, msg: Dict[str, Any]) -> None:
        if "text" not in msg:
            return
        chat = msg.get("chat", {})
        chat_id = chat.get("id")
        if str(chat_id) != self.cfg.allowed_chat_id:
            LOG.warning("Ignored message from unauthorized chat %s", chat_id)
            return
        text = msg["text"].strip()
        if not text.startswith("/"):
            return
        parts = text.split()
        name, _, target = parts[0][1:].partition("@")
        if target and self.username and target.lower() != self.username.lower():
            return  # addressed to another bot in a group
        name = name.lower()
        args = parts[1:]
        link = TASK_LINK_RE.match(name)
        if link:   # tapped /t_<id> or /p_<id>
            name, args = ("task" if link.group(1) == "t" else "project"), [link.group(2)]
        started = time.monotonic()

        if name not in self.COMMANDS:
            if chat.get("type") in ("group", "supergroup") and not target:
                return   # probably meant for another bot in the group: stay quiet
            reply: Reply = ("Unknown command. Send /help to see what I can do.", HELP_KEYBOARD)
        else:
            if self.COMMANDS[name] in self.NEEDS_DATA:
                self.typing(chat_id)   # instant feedback while the query runs
            reply = self.run_command(name, args)
        self.send(chat_id, *reply)
        LOG.info("chat=%s command=/%s args=%s replied in %.0f ms",
                 chat_id, name, args[:3], (time.monotonic() - started) * 1000)

    def handle_callback(self, query: Dict[str, Any]) -> None:
        """A button tap: rerun the command and update the same message in place."""
        message = query.get("message") or {}
        chat_id = message.get("chat", {}).get("id")
        if str(chat_id) != self.cfg.allowed_chat_id or "message_id" not in message:
            LOG.warning("Ignored button tap from unauthorized chat %s", chat_id)
            self.answer_callback(query.get("id", ""))
            return
        name, _, arg = (query.get("data") or "").partition(":")
        if name not in self.COMMANDS:
            self.answer_callback(query["id"], "This button is out of date, send /help")
            return
        started = time.monotonic()
        try:
            # The button shows a spinner until answered, so answer after the update lands.
            self.edit(chat_id, message["message_id"], *self.run_command(name, [arg] if arg else []))
        finally:
            self.answer_callback(query["id"])
        LOG.info("chat=%s button=%s replied in %.0f ms",
                 chat_id, query.get("data"), (time.monotonic() - started) * 1000)

    # ---- main loop

    def startup(self) -> None:
        me = self.poller.call("getMe", {})
        self.username = me.get("username", "")
        LOG.info("Logged in as @%s · data source: %s · allowed chat: %s",
                 self.username, self.cfg.describe(), self.cfg.allowed_chat_id)
        try:
            self.poller.call("setMyCommands", {"commands": [
                {"command": c, "description": d} for c, d in COMMAND_MENU]})
        except TelegramError as exc:
            LOG.warning("Could not register the command menu: %s", exc)
        try:
            self.backend.ping()
            LOG.info("Data source OK")
        except DataError as exc:
            LOG.warning("Data source not reachable yet: %s (bot keeps running)", exc)
        if self.cfg.drop_pending:
            pending = self.poller.call("getUpdates", {"offset": -1, "timeout": 0})
            if pending:
                self.offset = pending[-1]["update_id"] + 1
                LOG.info("Skipped commands sent while the bot was offline")

    def run(self) -> None:
        while True:
            try:
                self.startup()
                break
            except TelegramError as exc:
                if exc.code == 401:
                    raise ConfigError("Telegram rejected BOT_TOKEN (401 Unauthorized)")
                LOG.error("Startup failed: %s, retrying in %ss", exc, BACKOFF_S)
            except (http.client.HTTPException, OSError) as exc:
                LOG.error("Network error on startup: %s, retrying in %ss", exc, BACKOFF_S)
            time.sleep(BACKOFF_S)

        LOG.info("Polling for commands. Press Ctrl+C to stop.")
        while True:
            try:
                params: Dict[str, Any] = {"timeout": POLL_TIMEOUT_S,
                                          "allowed_updates": ["message", "callback_query"]}
                if self.offset is not None:
                    params["offset"] = self.offset
                updates = self.poller.call("getUpdates", params)
                for update in updates:
                    self.offset = update["update_id"] + 1
                    try:
                        self.handle_update(update)
                    except Exception:
                        LOG.exception("Failed to handle update %s", update.get("update_id"))
            except TelegramError as exc:
                if exc.code == 401:
                    raise ConfigError("Telegram rejected BOT_TOKEN (401 Unauthorized)")
                if exc.code == 409:
                    LOG.error("409 Conflict: another bot instance is polling, or a webhook is set")
                else:
                    LOG.error("Telegram API error: %s", exc)
                time.sleep(BACKOFF_S)
            except (http.client.HTTPException, OSError, ValueError) as exc:
                LOG.error("Network error: %s, retrying in %ss", exc, BACKOFF_S)
                time.sleep(BACKOFF_S)


# --------------------------------------------------------------------------- entry point

def main() -> int:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)-7s %(message)s",
                        datefmt="%Y-%m-%d %H:%M:%S")
    env_file = Path(os.environ.get("BOT_ENV_FILE") or Path(__file__).resolve().parent / ".env.bot.local")
    if load_env_file(env_file):
        LOG.info("Loaded settings from %s", env_file)

    try:
        cfg = Config()
    except ConfigError as exc:
        LOG.error("Config error: %s", exc)
        return 2

    def _on_sigterm(*_: Any) -> None:  # systemd stop -> same clean exit as Ctrl+C
        raise KeyboardInterrupt
    signal.signal(signal.SIGTERM, _on_sigterm)
    global DISPLAY_TZ
    DISPLAY_TZ = cfg.timezone
    backend = MockBackend() if cfg.mode == "mock" else MySQLBackend(cfg)
    try:
        Bot(cfg, backend).run()
    except ConfigError as exc:
        LOG.error("%s", exc)
        return 2
    except KeyboardInterrupt:
        pass
    LOG.info("Bot stopped.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
