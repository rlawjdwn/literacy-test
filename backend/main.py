from __future__ import annotations

import hashlib
import json
import random
import re
import secrets
import sqlite3
import uuid
from contextlib import closing
from datetime import datetime, time, timezone
from pathlib import Path
from typing import Literal, Optional
from urllib.parse import quote
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import PlainTextResponse
from pydantic import BaseModel, Field

from openai_codex_auth import chat


ROOT_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = ROOT_DIR / "runtime"
DB_PATH = DATA_DIR / "literacy_app.sqlite3"

try:
    LOCAL_TIMEZONE = ZoneInfo("Asia/Seoul")
except ZoneInfoNotFoundError:
    LOCAL_TIMEZONE = timezone.utc

DAILY_REVIEW_REQUIRED_CORRECT = 20
MIN_LEVEL = 1
MAX_LEVEL = 18
USER_STATUS_PENDING = "pending"
USER_STATUS_ACTIVE = "active"
USER_STATUS_BLOCKED = "blocked"

SCHOOL_LABELS = {
    "elementary": "초등학교",
    "middle": "중학교",
    "high": "고등학교",
}

GRADE_LIMITS = {
    "elementary": 6,
    "middle": 3,
    "high": 3,
}


app = FastAPI(title="LLM Literacy Quiz API")
app.add_middleware(
    CORSMiddleware,
    allow_origins=[
        "http://127.0.0.1:5173",
        "http://localhost:5173",
        "http://10.0.2.2:5173",
    ],
    allow_origin_regex=r"http://192\.168\.\d{1,3}\.\d{1,3}:5173",
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


class RegisterRequest(BaseModel):
    username: str = Field(min_length=2, max_length=30)
    password: str = Field(min_length=4, max_length=80)
    name: str = Field(min_length=1, max_length=30)
    age: int = Field(ge=7, le=19)
    school_level: Literal["elementary", "middle", "high"]
    grade: int = Field(ge=1, le=6)


class LoginRequest(BaseModel):
    username: str = Field(min_length=2, max_length=30)
    password: str = Field(min_length=4, max_length=80)


class QuestionRequest(BaseModel):
    subject: str = Field(min_length=1, max_length=40)
    mode: Literal["literacy", "term", "review"] = "literacy"


class AnswerRequest(BaseModel):
    question_id: int
    selected_index: int = Field(ge=0, le=3)
    reason: str = Field(min_length=5, max_length=800)


def now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def today_text() -> str:
    return datetime.now(LOCAL_TIMEZONE).date().isoformat()


def today_utc_bounds() -> tuple[str, str]:
    local_today = datetime.now(LOCAL_TIMEZONE).date()
    start_local = datetime.combine(local_today, time.min, tzinfo=LOCAL_TIMEZONE)
    end_local = datetime.combine(local_today, time.max, tzinfo=LOCAL_TIMEZONE)
    return (
        start_local.astimezone(timezone.utc).isoformat(),
        end_local.astimezone(timezone.utc).isoformat(),
    )


def connect_db() -> sqlite3.Connection:
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def ensure_column(
    db: sqlite3.Connection,
    table: str,
    column: str,
    definition: str,
) -> None:
    columns = {row["name"] for row in db.execute(f"PRAGMA table_info({table})").fetchall()}
    if column not in columns:
        db.execute(f"ALTER TABLE {table} ADD COLUMN {column} {definition}")


def init_db() -> None:
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    with closing(connect_db()) as db:
        db.executescript(
            """
            CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT NOT NULL UNIQUE,
                password_hash TEXT NOT NULL,
                salt TEXT NOT NULL,
                name TEXT NOT NULL,
                age INTEGER NOT NULL,
                school_level TEXT NOT NULL,
                grade INTEGER NOT NULL,
                status TEXT NOT NULL DEFAULT 'pending',
                created_at TEXT NOT NULL
            );

            CREATE TABLE IF NOT EXISTS sessions (
                token TEXT PRIMARY KEY,
                user_id INTEGER NOT NULL,
                created_at TEXT NOT NULL,
                FOREIGN KEY (user_id) REFERENCES users(id)
            );

            CREATE TABLE IF NOT EXISTS subject_progress (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                subject TEXT NOT NULL,
                current_level INTEGER NOT NULL,
                streak_correct INTEGER NOT NULL DEFAULT 0,
                streak_wrong INTEGER NOT NULL DEFAULT 0,
                total_correct INTEGER NOT NULL DEFAULT 0,
                total_answered INTEGER NOT NULL DEFAULT 0,
                updated_at TEXT NOT NULL,
                UNIQUE(user_id, subject),
                FOREIGN KEY (user_id) REFERENCES users(id)
            );

            CREATE TABLE IF NOT EXISTS questions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                subject TEXT NOT NULL,
                mode TEXT NOT NULL,
                difficulty INTEGER NOT NULL,
                title TEXT NOT NULL,
                passage TEXT NOT NULL,
                question TEXT NOT NULL,
                options_json TEXT NOT NULL,
                correct_index INTEGER NOT NULL,
                explanation TEXT NOT NULL,
                source TEXT NOT NULL,
                created_at TEXT NOT NULL,
                FOREIGN KEY (user_id) REFERENCES users(id)
            );

            CREATE TABLE IF NOT EXISTS answers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                question_id INTEGER NOT NULL,
                selected_index INTEGER NOT NULL,
                is_correct INTEGER NOT NULL,
                difficulty_before INTEGER NOT NULL,
                difficulty_after INTEGER NOT NULL,
                created_at TEXT NOT NULL,
                FOREIGN KEY (user_id) REFERENCES users(id),
                FOREIGN KEY (question_id) REFERENCES questions(id)
            );

            CREATE TABLE IF NOT EXISTS theory_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                study_date TEXT NOT NULL,
                content TEXT NOT NULL,
                source TEXT NOT NULL,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL,
                UNIQUE(user_id, study_date),
                FOREIGN KEY (user_id) REFERENCES users(id)
            );

            CREATE TABLE IF NOT EXISTS subject_theory_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                study_date TEXT NOT NULL,
                subject TEXT NOT NULL,
                content TEXT NOT NULL,
                source TEXT NOT NULL,
                created_at TEXT NOT NULL,
                updated_at TEXT NOT NULL,
                UNIQUE(user_id, study_date, subject),
                FOREIGN KEY (user_id) REFERENCES users(id)
            );
            """
        )
        ensure_column(db, "users", "status", "TEXT NOT NULL DEFAULT 'pending'")
        ensure_column(db, "answers", "reason", "TEXT NOT NULL DEFAULT ''")
        ensure_column(db, "answers", "socratic_feedback", "TEXT NOT NULL DEFAULT ''")
        ensure_column(db, "answers", "socratic_question", "TEXT NOT NULL DEFAULT ''")
        ensure_column(db, "answers", "reasoning_quality", "TEXT NOT NULL DEFAULT 'not_reviewed'")
        db.commit()


init_db()


def clean_username(username: str) -> str:
    return username.strip().lower()


def hash_password(password: str, salt: str) -> str:
    digest = hashlib.pbkdf2_hmac(
        "sha256",
        password.encode("utf-8"),
        salt.encode("utf-8"),
        120_000,
    )
    return digest.hex()


def create_session(db: sqlite3.Connection, user_id: int) -> str:
    token = uuid.uuid4().hex
    db.execute(
        "INSERT INTO sessions (token, user_id, created_at) VALUES (?, ?, ?)",
        (token, user_id, now_iso()),
    )
    return token


def public_user(row: sqlite3.Row) -> dict:
    expected = expected_level(row["age"], row["school_level"], row["grade"])
    return {
        "id": row["id"],
        "username": row["username"],
        "name": row["name"],
        "age": row["age"],
        "school_level": row["school_level"],
        "school_label": SCHOOL_LABELS[row["school_level"]],
        "grade": row["grade"],
        "status": row["status"],
        "is_approved": row["status"] == USER_STATUS_ACTIVE,
        "expected_level": expected,
        "expected_label": level_label(expected),
    }


def get_authenticated_user(authorization: Optional[str] = Header(default=None)) -> dict:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="로그인이 필요합니다.")

    token = authorization.replace("Bearer ", "", 1).strip()
    with closing(connect_db()) as db:
        row = db.execute(
            """
            SELECT users.*
            FROM sessions
            JOIN users ON users.id = sessions.user_id
            WHERE sessions.token = ?
            """,
            (token,),
        ).fetchone()

    if not row:
        raise HTTPException(status_code=401, detail="세션이 만료되었습니다.")
    return dict(row)


def get_current_user(user: dict = Depends(get_authenticated_user)) -> dict:
    if user["status"] == USER_STATUS_ACTIVE:
        return user
    if user["status"] == USER_STATUS_BLOCKED:
        raise HTTPException(status_code=403, detail="차단된 계정입니다.")
    raise HTTPException(status_code=403, detail="관리자 승인 후 사용할 수 있습니다.")


def validate_grade(school_level: str, grade: int) -> None:
    if grade > GRADE_LIMITS[school_level]:
        label = SCHOOL_LABELS[school_level]
        raise HTTPException(status_code=400, detail=f"{label} 학년 값이 맞지 않습니다.")


def expected_level(age: int, school_level: str, grade: int) -> int:
    if school_level == "elementary":
        return clamp_level(grade)
    if school_level == "middle":
        return clamp_level(6 + grade)
    if school_level == "high":
        return clamp_level(9 + grade)
    return clamp_level(age - 6)


def clamp_level(level: int) -> int:
    return max(MIN_LEVEL, min(MAX_LEVEL, level))


def level_label(level: int) -> str:
    if level <= 6:
        return f"초등 {level}학년"
    if level <= 9:
        return f"중등 {level - 6}학년"
    if level <= 12:
        return f"고등 {level - 9}학년"

    advanced_labels = {
        13: "학부 기초",
        14: "학부 중급",
        15: "학부 심화",
        16: "현업 입문",
        17: "현업 실무",
        18: "현업 심화",
    }
    return advanced_labels.get(clamp_level(level), "현업 심화")


def difficulty_guidance(level: int) -> str:
    level = clamp_level(level)
    if level <= 6:
        return "초등학생 수준의 짧은 지문, 생활 속 예시, 명확한 단서 중심"
    if level <= 9:
        return "중학생 수준의 개념 비교, 원인과 결과, 간단한 자료 해석"
    if level <= 12:
        return "고등학생 수준의 추론, 주장과 근거 평가, 낯선 개념의 맥락 이해"
    if level == 13:
        return "학부 1학년 수준의 기본 이론 적용, 전공 입문 용어, 짧은 사례 분석"
    if level == 14:
        return "학부 중급 수준의 개념 간 관계 비교, 간단한 연구/보고서 문장 해석"
    if level == 15:
        return "학부 심화 수준의 논증 구조 평가, 데이터나 정책/실험 결과의 한계 해석"
    if level == 16:
        return "현업 입문 수준의 실무 상황 판단, 요구사항과 제약 조건 읽기"
    if level == 17:
        return "현업 실무 수준의 트레이드오프 분석, 지표/리스크/이해관계자 관점 비교"
    return "현업 심화 수준의 복합 문제 진단, 전략적 의사결정, 근거의 신뢰도 평가"


def compare_to_expected(current_level: int, expected: int) -> dict:
    gap = current_level - expected
    if gap == 0:
        message = "현재 학년 기준과 비슷한 난이도입니다."
    elif gap > 0:
        message = f"현재 학년 기준보다 {gap}단계 높은 난이도입니다."
    else:
        message = f"현재 학년 기준보다 {abs(gap)}단계 쉬운 난이도입니다."
    return {"gap": gap, "message": message}


def get_or_create_progress(
    db: sqlite3.Connection,
    user: dict,
    subject: str,
) -> sqlite3.Row:
    row = db.execute(
        "SELECT * FROM subject_progress WHERE user_id = ? AND subject = ?",
        (user["id"], subject),
    ).fetchone()
    if row:
        return row

    start_level = expected_level(user["age"], user["school_level"], user["grade"])
    db.execute(
        """
        INSERT INTO subject_progress
            (user_id, subject, current_level, updated_at)
        VALUES (?, ?, ?, ?)
        """,
        (user["id"], subject, start_level, now_iso()),
    )
    db.commit()
    return db.execute(
        "SELECT * FROM subject_progress WHERE user_id = ? AND subject = ?",
        (user["id"], subject),
    ).fetchone()


def progress_payload(row: sqlite3.Row, user: dict) -> dict:
    expected = expected_level(user["age"], user["school_level"], user["grade"])
    total = row["total_answered"]
    accuracy = round((row["total_correct"] / total) * 100) if total else None
    comparison = compare_to_expected(row["current_level"], expected)
    return {
        "subject": row["subject"],
        "current_level": row["current_level"],
        "current_label": level_label(row["current_level"]),
        "expected_level": expected,
        "expected_label": level_label(expected),
        "gap": comparison["gap"],
        "comparison_message": comparison["message"],
        "total_correct": row["total_correct"],
        "total_answered": total,
        "accuracy": accuracy,
        "streak_correct": row["streak_correct"],
        "streak_wrong": row["streak_wrong"],
        "updated_at": row["updated_at"],
    }


def daily_stats(db: sqlite3.Connection, user_id: int) -> dict:
    start_at, end_at = today_utc_bounds()
    row = db.execute(
        """
        SELECT
            COUNT(*) AS answered,
            COALESCE(SUM(is_correct), 0) AS correct
        FROM answers
        WHERE user_id = ?
          AND created_at BETWEEN ? AND ?
        """,
        (user_id, start_at, end_at),
    ).fetchone()
    correct = int(row["correct"] or 0)
    answered = int(row["answered"] or 0)
    remaining = max(0, DAILY_REVIEW_REQUIRED_CORRECT - correct)
    return {
        "date": today_text(),
        "answered": answered,
        "correct": correct,
        "required_correct": DAILY_REVIEW_REQUIRED_CORRECT,
        "remaining_for_review": remaining,
        "review_unlocked": correct >= DAILY_REVIEW_REQUIRED_CORRECT,
    }


def answered_questions_for_today(
    db: sqlite3.Connection,
    user_id: int,
    subject: Optional[str] = None,
) -> list[sqlite3.Row]:
    start_at, end_at = today_utc_bounds()
    params: list[object] = [user_id, start_at, end_at]
    subject_filter = ""
    if subject:
        subject_filter = "AND questions.subject = ?"
        params.append(subject)

    return db.execute(
        f"""
        SELECT
            answers.is_correct,
            answers.selected_index,
            answers.reason,
            answers.socratic_feedback,
            answers.socratic_question,
            answers.reasoning_quality,
            questions.subject,
            questions.mode,
            questions.title,
            questions.passage,
            questions.question,
            questions.options_json,
            questions.correct_index,
            questions.explanation,
            questions.difficulty
        FROM answers
        JOIN questions ON questions.id = answers.question_id
        WHERE answers.user_id = ?
          AND answers.created_at BETWEEN ? AND ?
          {subject_filter}
        ORDER BY answers.created_at ASC
        """,
        params,
    ).fetchall()


def daily_subject_stats(db: sqlite3.Connection, user_id: int, subject: str) -> dict:
    rows = answered_questions_for_today(db, user_id, subject)
    correct = sum(1 for row in rows if row["is_correct"])
    return {
        "date": today_text(),
        "subject": subject,
        "answered": len(rows),
        "correct": correct,
    }


def correct_questions_for_review(db: sqlite3.Connection, user_id: int) -> list[sqlite3.Row]:
    return db.execute(
        """
        SELECT
            questions.subject,
            questions.mode,
            questions.title,
            questions.question,
            questions.explanation,
            questions.difficulty
        FROM answers
        JOIN questions ON questions.id = answers.question_id
        WHERE answers.user_id = ?
          AND answers.is_correct = 1
        ORDER BY answers.created_at DESC
        LIMIT 40
        """,
        (user_id,),
    ).fetchall()


def normalize_subject(subject: str) -> str:
    return re.sub(r"\s+", " ", subject).strip()


def parse_json_from_text(text: str) -> dict:
    cleaned = text.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```[a-zA-Z]*", "", cleaned).strip()
        cleaned = re.sub(r"```$", "", cleaned).strip()

    try:
        return json.loads(cleaned)
    except json.JSONDecodeError:
        match = re.search(r"\{.*\}", cleaned, re.DOTALL)
        if not match:
            raise
        return json.loads(match.group(0))


def validate_question_data(data: dict) -> dict:
    options = data.get("options")
    correct_index = data.get("correct_index")
    if not isinstance(options, list) or len(options) != 4:
        raise ValueError("options must contain exactly four choices")
    if not isinstance(correct_index, int) or correct_index not in [0, 1, 2, 3]:
        raise ValueError("correct_index must be 0, 1, 2, or 3")

    return {
        "title": str(data.get("title") or "맞춤 문제"),
        "passage": str(data.get("passage") or ""),
        "question": str(data.get("question") or ""),
        "options": [str(option) for option in options],
        "correct_index": correct_index,
        "explanation": str(data.get("explanation") or ""),
    }


def question_payload(row: sqlite3.Row) -> dict:
    return {
        "id": row["id"],
        "subject": row["subject"],
        "mode": row["mode"],
        "difficulty": row["difficulty"],
        "difficulty_label": level_label(row["difficulty"]),
        "title": row["title"],
        "passage": row["passage"],
        "question": row["question"],
        "options": json.loads(row["options_json"]),
        "source": row["source"],
        "created_at": row["created_at"],
    }


def find_unanswered_question(
    db: sqlite3.Connection,
    user_id: int,
    subject: Optional[str] = None,
    mode: Optional[str] = None,
) -> Optional[sqlite3.Row]:
    sql = """
        SELECT questions.*
        FROM questions
        WHERE questions.user_id = ?
          AND NOT EXISTS (
              SELECT 1
              FROM answers
              WHERE answers.question_id = questions.id
                AND answers.user_id = questions.user_id
          )
    """
    params: list[object] = [user_id]
    if subject:
        sql += " AND questions.subject = ?"
        params.append(subject)
    if mode:
        sql += " AND questions.mode = ?"
        params.append(mode)
    sql += " ORDER BY questions.created_at DESC LIMIT 1"
    return db.execute(sql, params).fetchone()


def recent_subject_questions(
    db: sqlite3.Connection,
    user_id: int,
    subject: str,
    mode: str,
    limit: int = 8,
) -> list[dict]:
    rows = db.execute(
        """
        SELECT title, passage, question, explanation, created_at
        FROM questions
        WHERE user_id = ?
          AND subject = ?
          AND mode = ?
        ORDER BY created_at DESC
        LIMIT ?
        """,
        (user_id, subject, mode, limit),
    ).fetchall()
    return [
        {
            "title": row["title"],
            "passage": row["passage"][:220],
            "question": row["question"],
            "explanation": row["explanation"][:180],
        }
        for row in rows
    ]


def fallback_question(subject: str, mode: str, difficulty: int) -> dict:
    if mode == "term":
        question = f"다음 중 '{subject}' 분야의 용어를 공부하는 방법으로 가장 알맞은 것은?"
        options = [
            "용어의 뜻과 실제 사용 예를 함께 확인한다.",
            "모르는 용어는 모두 외우지 않고 넘어간다.",
            "단어의 첫 글자만 보고 의미를 추측한다.",
            "설명 없이 정답만 반복해서 외운다.",
        ]
    else:
        question = f"다음 글을 읽고 '{subject}' 분야의 문해력에 가장 도움이 되는 태도를 고르세요."
        options = [
            "핵심 주장과 근거를 나누어 확인한다.",
            "긴 문장은 읽지 않고 결론만 외운다.",
            "모르는 단어가 나오면 전체 내용을 포기한다.",
            "제목만 보고 글의 뜻을 확정한다.",
        ]

    correct = options[0]
    random.shuffle(options)
    return {
        "title": f"{subject} 기본 점검",
        "passage": (
            f"{subject} 분야의 글은 용어, 사례, 근거가 함께 나오는 경우가 많습니다. "
            f"현재 난이도는 {level_label(difficulty)} 수준입니다."
        ),
        "question": question,
        "options": options,
        "correct_index": options.index(correct),
        "explanation": "문해력은 단순 암기보다 뜻, 예시, 근거를 함께 확인할 때 안정적으로 올라갑니다.",
        "source": "fallback",
    }


def generate_question(
    user: dict,
    subject: str,
    mode: str,
    difficulty: int,
    recent_questions: Optional[list[dict]] = None,
) -> dict:
    mode_label = "용어 이해" if mode == "term" else "문해력"
    recent_questions = recent_questions or []
    variation_seed = secrets.token_hex(4)
    system_prompt = """
너는 학습자의 현재 수준에 맞춰 문해력 문제를 내는 튜터입니다.
반드시 JSON 하나만 반환하세요. 마크다운, 설명 문장, 코드블록은 쓰지 마세요.
JSON 형식:
{
  "title": "짧은 제목",
  "passage": "학생 수준에 맞는 짧은 지문",
  "question": "객관식 질문",
  "options": ["선택지1", "선택지2", "선택지3", "선택지4"],
  "correct_index": 0,
  "explanation": "정답과 오답 이유를 쉬운 말로 설명"
}
규칙:
- options는 정확히 4개입니다.
- correct_index는 0부터 3 사이의 숫자입니다.
- 지문과 선택지는 요청 난이도에 맞춥니다.
- 학부/현업 난이도에서는 어려운 개념을 쓰되, 한국어 문장은 불필요하게 꼬지 않습니다.
- 현업 난이도에서는 단순 지식 암기보다 사례, 조건, 지표, 리스크, 의사결정 근거를 읽게 만듭니다.
- 문제는 하나만 만듭니다.
- 최근 문제와 같은 핵심 개념, 같은 제목, 같은 지문 구조, 같은 정답 논리를 반복하지 않습니다.
- 같은 분야라도 매번 다른 하위 주제, 다른 상황, 다른 자료 해석 방식으로 냅니다.
- 최근 문제와 비슷하다고 느껴지면 완전히 다른 하위 주제로 바꿉니다.
""".strip()
    user_prompt = f"""
학생 정보:
- 이름: {user["name"]}
- 나이: {user["age"]}세
- 학교: {SCHOOL_LABELS[user["school_level"]]} {user["grade"]}학년
- 기준 학년 난이도: {level_label(expected_level(user["age"], user["school_level"], user["grade"]))}

출제 요청:
- 분야: {subject}
- 테스트 종류: {mode_label}
- 이번 문제 난이도: {level_label(difficulty)} 수준
- 난이도 가이드: {difficulty_guidance(difficulty)}
- 다양성 코드: {variation_seed}

최근 같은 분야에서 이미 낸 문제:
{json.dumps(recent_questions, ensure_ascii=False, indent=2)}

이 학생이 풀 수 있는 한국어 객관식 문제를 만들어 주세요.
위 최근 문제와 주제나 정답 논리가 겹치면 안 됩니다.
예를 들어 의학 분야라면 항생제만 반복하지 말고, 예방접종, 임상시험, 영양 표시, 혈압, 응급처치, 감염 예방, 의료 통계, 만성질환 관리처럼 서로 다른 하위 주제를 번갈아 사용하세요.
학부/현업 난이도라면 같은 분야에서도 입문 지식 확인을 넘어서 자료 해석, 기준 적용, 한계 판단, 실무적 선택의 이유를 묻는 문제로 만드세요.
""".strip()

    try:
        raw = chat(
            user_prompt,
            system_prompt=system_prompt,
        )
        data = validate_question_data(parse_json_from_text(raw))
        data["source"] = "llm"
        return data
    except Exception as exc:
        print(f"[question-generation] LLM failed, using fallback: {exc}")
        return fallback_question(subject, mode, difficulty)


def fallback_theory_note(rows: list[sqlite3.Row], subject: str) -> str:
    if not rows:
        return (
            f"# {subject} 오늘 이론집 - {today_text()}\n\n"
            "오늘 이 분야에서 푼 문제가 아직 없습니다.\n\n"
            "문제를 몇 개 풀면 오늘 배운 내용을 이론집으로 정리할 수 있습니다."
        )

    lines = [
        f"# {subject} 오늘 이론집 - {today_text()}",
        "",
        "## 오늘 공부한 분야",
        subject,
        "",
        "## 복습 방법",
        "1. 문제에 나온 핵심 용어의 뜻을 자기 말로 다시 적어봅니다.",
        "2. 정답 해설에서 중요한 문장을 골라 예시를 하나 붙입니다.",
        "3. 틀린 문제는 왜 다른 선택지가 틀렸는지 비교합니다.",
        "",
        "## 오늘 나온 문제",
    ]
    for index, row in enumerate(rows, start=1):
        result = "정답" if row["is_correct"] else "오답"
        lines.extend(
            [
                f"{index}. [{row['subject']}] {row['question']}",
                f"   - 결과: {result}",
                f"   - 내 이유: {row['reason'] or '기록 없음'}",
                f"   - 다시 생각할 질문: {row['socratic_question'] or '기록 없음'}",
                f"   - 핵심: {row['explanation']}",
            ]
        )
    return "\n".join(lines)


def generate_theory_note(user: dict, rows: list[sqlite3.Row], subject: str) -> dict:
    if not rows:
        return {"content": fallback_theory_note(rows, subject), "source": "fallback"}

    study_items = []
    for row in rows[-20:]:
        options = json.loads(row["options_json"])
        correct_text = options[row["correct_index"]]
        selected_text = options[row["selected_index"]]
        study_items.append(
            {
                "subject": row["subject"],
                "title": row["title"],
                "question": row["question"],
                "selected": selected_text,
                "correct": correct_text,
                "is_correct": bool(row["is_correct"]),
                "student_reason": row["reason"],
                "socratic_feedback": row["socratic_feedback"],
                "follow_up_question": row["socratic_question"],
                "reasoning_quality": row["reasoning_quality"],
                "explanation": row["explanation"],
            }
        )

    system_prompt = """
너는 초중고 학생을 위한 복습 이론집을 만드는 선생님입니다.
학생이 오늘 푼 문제 목록을 보고, txt 파일로 저장해도 읽기 좋은 한국어 이론집을 작성하세요.
마크다운 표는 쓰지 말고, 제목/소제목/번호 목록만 사용하세요.
너무 길지 않게 핵심 개념, 헷갈린 점, 내일 복습할 질문을 정리하세요.
""".strip()
    user_prompt = f"""
학생:
- 이름: {user["name"]}
- 학교: {SCHOOL_LABELS[user["school_level"]]} {user["grade"]}학년
- 기준 난이도: {level_label(expected_level(user["age"], user["school_level"], user["grade"]))}

오늘 날짜: {today_text()}
이론집 분야: {subject}
오늘 이 분야에서 푼 문제 목록:
{json.dumps(study_items, ensure_ascii=False, indent=2)}

위 내용을 바탕으로 '{subject}' 분야만 다루는 오늘의 이론집을 만들어 주세요.
""".strip()

    try:
        return {"content": chat(user_prompt, system_prompt=system_prompt), "source": "llm"}
    except Exception as exc:
        print(f"[theory-note] LLM failed, using fallback: {exc}")
        return {"content": fallback_theory_note(rows, subject), "source": "fallback"}


def generate_review_question(user: dict, rows: list[sqlite3.Row]) -> dict:
    if not rows:
        return fallback_question("종합 복습", "review", expected_level(user["age"], user["school_level"], user["grade"]))

    review_items = [
        {
            "subject": row["subject"],
            "question": row["question"],
            "explanation": row["explanation"],
            "difficulty": level_label(row["difficulty"]),
        }
        for row in rows
    ]
    difficulty = round(sum(row["difficulty"] for row in rows) / len(rows))
    difficulty = clamp_level(difficulty)

    system_prompt = """
너는 학습자가 지금까지 맞힌 문제를 바탕으로 종합 복습 테스트를 만드는 튜터입니다.
반드시 JSON 하나만 반환하세요. 마크다운, 설명 문장, 코드블록은 쓰지 마세요.
JSON 형식:
{
  "title": "짧은 제목",
  "passage": "여러 분야를 연결하는 짧은 지문",
  "question": "객관식 질문",
  "options": ["선택지1", "선택지2", "선택지3", "선택지4"],
  "correct_index": 0,
  "explanation": "정답과 오답 이유"
}
규칙:
- 학생이 맞힌 개념을 그대로 반복하지 말고, 서로 연결해서 확인합니다.
- options는 정확히 4개입니다.
- correct_index는 0부터 3 사이입니다.
- 학부/현업 난이도에서는 단순 암기보다 사례, 지표, 리스크, 판단 기준을 연결해 묻습니다.
""".strip()
    user_prompt = f"""
학생:
- 이름: {user["name"]}
- 학교: {SCHOOL_LABELS[user["school_level"]]} {user["grade"]}학년
- 종합 테스트 난이도: {level_label(difficulty)}
- 난이도 가이드: {difficulty_guidance(difficulty)}

지금까지 맞힌 문제 기록:
{json.dumps(review_items, ensure_ascii=False, indent=2)}

이 기록을 바탕으로 종합 복습 객관식 문제 1개를 만들어 주세요.
""".strip()

    try:
        raw = chat(user_prompt, system_prompt=system_prompt)
        data = validate_question_data(parse_json_from_text(raw))
        data["source"] = "llm"
        data["difficulty"] = difficulty
        return data
    except Exception as exc:
        print(f"[review-question] LLM failed, using fallback: {exc}")
        data = fallback_question("종합 복습", "review", difficulty)
        data["difficulty"] = difficulty
        return data


def validate_socratic_data(data: dict, is_correct: bool) -> dict:
    feedback = str(data.get("feedback") or "").strip()
    follow_up = str(data.get("follow_up_question") or "").strip()
    quality = str(data.get("reasoning_quality") or "partial").strip()
    if quality not in {"strong", "partial", "weak"}:
        quality = "partial"

    if not feedback:
        feedback = (
            "선택과 이유가 잘 연결되어 있는지 지문에서 근거 문장을 다시 확인해 보세요."
            if not is_correct
            else "선택한 답과 이유가 지문의 핵심 근거와 잘 이어지는지 한 번 더 정리해 보세요."
        )
    if not follow_up:
        follow_up = (
            "네가 고른 선택지를 뒷받침하는 문장은 지문 어디에 있나요?"
            if not is_correct
            else "같은 기준을 다른 글에 적용한다면 어떤 단서를 먼저 확인할 수 있을까요?"
        )

    return {
        "feedback": feedback,
        "follow_up_question": follow_up,
        "reasoning_quality": quality,
    }


def fallback_socratic_feedback(
    question: sqlite3.Row,
    selected_index: int,
    reason: str,
    is_correct: bool,
) -> dict:
    options = json.loads(question["options_json"])
    selected_text = options[selected_index]
    if is_correct:
        return {
            "feedback": (
                f"'{selected_text}'을 고른 이유를 직접 적은 점이 중요합니다. "
                "이제 그 이유가 지문의 어떤 표현과 연결되는지 한 문장으로 더 압축해 보세요."
            ),
            "follow_up_question": "이 문제와 비슷한 글을 다시 읽는다면 어떤 단서를 먼저 찾겠나요?",
            "reasoning_quality": "strong" if len(reason) >= 30 else "partial",
        }

    return {
        "feedback": (
            f"'{selected_text}'을 고른 이유가 아직 지문의 핵심 단서와 충분히 연결되지 않았습니다. "
            "정답을 바로 외우기보다 선택지와 지문 표현이 서로 맞물리는지 다시 비교해 보세요."
        ),
        "follow_up_question": "네가 쓴 이유를 뒷받침하는 문장과, 그 이유와 충돌하는 문장을 각각 찾을 수 있나요?",
        "reasoning_quality": "weak" if len(reason) < 20 else "partial",
    }


def generate_socratic_feedback(
    user: dict,
    question: sqlite3.Row,
    selected_index: int,
    reason: str,
    is_correct: bool,
) -> dict:
    options = json.loads(question["options_json"])
    selected_text = options[selected_index]
    base_payload = {
        "student": {
            "name": user["name"],
            "school": f"{SCHOOL_LABELS[user['school_level']]} {user['grade']}학년",
        },
        "question": {
            "subject": question["subject"],
            "mode": question["mode"],
            "title": question["title"],
            "passage": question["passage"],
            "question": question["question"],
            "options": options,
        },
        "student_answer": {
            "selected_option": selected_text,
            "student_reason": reason,
            "is_correct": is_correct,
        },
    }
    if is_correct:
        base_payload["teacher_reference"] = {
            "correct_option": options[question["correct_index"]],
            "explanation": question["explanation"],
        }

    system_prompt = """
너는 초중고 학생의 문해력을 키우는 소크라틱 튜터입니다.
학생의 선택 이유를 읽고, 학생이 근거를 스스로 다시 확인하도록 돕습니다.
반드시 JSON 하나만 반환하세요. 마크다운, 코드블록, 추가 설명은 쓰지 마세요.
JSON 형식:
{
  "feedback": "학생의 이유에 대한 짧은 피드백",
  "follow_up_question": "학생이 지문을 다시 보며 답할 꼬리질문 1개",
  "reasoning_quality": "strong|partial|weak"
}
규칙:
- feedback은 초중고 학생이 이해할 수 있는 쉬운 말로 씁니다.
- follow_up_question은 정답 암기가 아니라 근거 찾기, 비교하기, 자기 말로 설명하기를 유도합니다.
- 학생이 틀렸다면 정답 선택지를 직접 말하지 말고, 지문과 선택지를 다시 비교하게 만드세요.
- 학생이 맞혔다면 좋은 근거를 더 선명하게 정리하도록 돕고, 짧은 전이 질문을 던지세요.
""".strip()
    user_prompt = f"""
다음 제출 내용을 보고 소크라틱 피드백을 JSON으로 작성하세요.
학생이 틀린 경우에는 정답 선택지를 직접 공개하지 마세요.

{json.dumps(base_payload, ensure_ascii=False, indent=2)}
""".strip()

    try:
        raw = chat(user_prompt, system_prompt=system_prompt)
        return validate_socratic_data(parse_json_from_text(raw), is_correct)
    except Exception as exc:
        print(f"[socratic-feedback] LLM failed, using fallback: {exc}")
        return fallback_socratic_feedback(question, selected_index, reason, is_correct)


def move_level_after_answer(row: sqlite3.Row, is_correct: bool) -> dict:
    current_level = row["current_level"]
    streak_correct = row["streak_correct"]
    streak_wrong = row["streak_wrong"]

    if is_correct:
        streak_correct += 1
        streak_wrong = 0
        if streak_correct >= 2:
            current_level = clamp_level(current_level + 1)
            streak_correct = 0
    else:
        streak_wrong += 1
        streak_correct = 0
        if streak_wrong >= 2:
            current_level = clamp_level(current_level - 1)
            streak_wrong = 0

    return {
        "current_level": current_level,
        "streak_correct": streak_correct,
        "streak_wrong": streak_wrong,
    }


@app.get("/api/health")
def health() -> dict:
    return {"ok": True}


@app.post("/api/auth/register")
def register(payload: RegisterRequest) -> dict:
    validate_grade(payload.school_level, payload.grade)
    username = clean_username(payload.username)
    salt = secrets.token_hex(16)
    password_hash = hash_password(payload.password, salt)

    with closing(connect_db()) as db:
        exists = db.execute(
            "SELECT id FROM users WHERE username = ?",
            (username,),
        ).fetchone()
        if exists:
            raise HTTPException(status_code=409, detail="이미 사용 중인 아이디입니다.")

        cursor = db.execute(
            """
            INSERT INTO users
                (username, password_hash, salt, name, age, school_level, grade, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                username,
                password_hash,
                salt,
                payload.name.strip(),
                payload.age,
                payload.school_level,
                payload.grade,
                now_iso(),
            ),
        )
        token = create_session(db, cursor.lastrowid)
        db.commit()
        row = db.execute("SELECT * FROM users WHERE id = ?", (cursor.lastrowid,)).fetchone()

    return {"token": token, "user": public_user(row)}


@app.post("/api/auth/login")
def login(payload: LoginRequest) -> dict:
    username = clean_username(payload.username)
    with closing(connect_db()) as db:
        row = db.execute("SELECT * FROM users WHERE username = ?", (username,)).fetchone()
        if not row:
            raise HTTPException(status_code=401, detail="아이디 또는 비밀번호가 맞지 않습니다.")

        password_hash = hash_password(payload.password, row["salt"])
        if password_hash != row["password_hash"]:
            raise HTTPException(status_code=401, detail="아이디 또는 비밀번호가 맞지 않습니다.")

        token = create_session(db, row["id"])
        db.commit()

    return {"token": token, "user": public_user(row)}


@app.get("/api/me")
def me(user: dict = Depends(get_authenticated_user)) -> dict:
    return {"user": public_user(user)}


@app.post("/api/questions")
def create_question(
    payload: QuestionRequest,
    user: dict = Depends(get_current_user),
) -> dict:
    subject = normalize_subject(payload.subject)
    with closing(connect_db()) as db:
        progress = get_or_create_progress(db, user, subject)
        pending = find_unanswered_question(db, user["id"], subject, payload.mode)
        if pending:
            return {
                "question": question_payload(pending),
                "progress": progress_payload(progress, user),
                "reused": True,
            }

        difficulty = progress["current_level"]
        recent_questions = recent_subject_questions(
            db,
            user["id"],
            subject,
            payload.mode,
        )
        question_data = generate_question(
            user,
            subject,
            payload.mode,
            difficulty,
            recent_questions,
        )

        cursor = db.execute(
            """
            INSERT INTO questions
                (user_id, subject, mode, difficulty, title, passage, question,
                 options_json, correct_index, explanation, source, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                user["id"],
                subject,
                payload.mode,
                difficulty,
                question_data["title"],
                question_data["passage"],
                question_data["question"],
                json.dumps(question_data["options"], ensure_ascii=False),
                question_data["correct_index"],
                question_data["explanation"],
                question_data["source"],
                now_iso(),
            ),
        )
        db.commit()
        fresh_progress = db.execute(
            "SELECT * FROM subject_progress WHERE user_id = ? AND subject = ?",
            (user["id"], subject),
        ).fetchone()

    return {
        "question": question_payload(
            {
                "id": cursor.lastrowid,
                "subject": subject,
                "mode": payload.mode,
                "difficulty": difficulty,
                "title": question_data["title"],
                "passage": question_data["passage"],
                "question": question_data["question"],
                "options_json": json.dumps(question_data["options"], ensure_ascii=False),
                "source": question_data["source"],
                "created_at": now_iso(),
            }
        ),
        "progress": progress_payload(fresh_progress, user),
        "reused": False,
    }


@app.get("/api/questions/pending")
def get_pending_question(
    subject: Optional[str] = None,
    mode: Optional[Literal["literacy", "term", "review"]] = None,
    user: dict = Depends(get_current_user),
) -> dict:
    clean_subject = normalize_subject(subject) if subject else None
    with closing(connect_db()) as db:
        pending = find_unanswered_question(db, user["id"], clean_subject, mode)
        if not pending:
            return {"exists": False, "question": None}

        progress = get_or_create_progress(db, user, pending["subject"])
        return {
            "exists": True,
            "question": question_payload(pending),
            "progress": progress_payload(progress, user),
        }


@app.post("/api/answers")
def submit_answer(
    payload: AnswerRequest,
    user: dict = Depends(get_current_user),
) -> dict:
    with closing(connect_db()) as db:
        question = db.execute(
            "SELECT * FROM questions WHERE id = ? AND user_id = ?",
            (payload.question_id, user["id"]),
        ).fetchone()
        if not question:
            raise HTTPException(status_code=404, detail="문제를 찾을 수 없습니다.")

        already_answered = db.execute(
            "SELECT id FROM answers WHERE question_id = ? AND user_id = ?",
            (payload.question_id, user["id"]),
        ).fetchone()
        if already_answered:
            raise HTTPException(status_code=409, detail="이미 제출한 문제입니다.")

        progress = get_or_create_progress(db, user, question["subject"])
        is_correct = payload.selected_index == question["correct_index"]
        reason = payload.reason.strip()
        if len(reason) < 5:
            raise HTTPException(status_code=400, detail="선택한 이유를 5자 이상 적어주세요.")
        socratic = generate_socratic_feedback(
            user,
            question,
            payload.selected_index,
            reason,
            is_correct,
        )
        moved = move_level_after_answer(progress, is_correct)
        difficulty_before = progress["current_level"]
        difficulty_after = moved["current_level"]

        db.execute(
            """
            UPDATE subject_progress
            SET current_level = ?,
                streak_correct = ?,
                streak_wrong = ?,
                total_correct = total_correct + ?,
                total_answered = total_answered + 1,
                updated_at = ?
            WHERE id = ?
            """,
            (
                moved["current_level"],
                moved["streak_correct"],
                moved["streak_wrong"],
                1 if is_correct else 0,
                now_iso(),
                progress["id"],
            ),
        )
        db.execute(
            """
            INSERT INTO answers
                (user_id, question_id, selected_index, is_correct,
                 difficulty_before, difficulty_after, reason, socratic_feedback,
                 socratic_question, reasoning_quality, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                user["id"],
                payload.question_id,
                payload.selected_index,
                1 if is_correct else 0,
                difficulty_before,
                difficulty_after,
                reason,
                socratic["feedback"],
                socratic["follow_up_question"],
                socratic["reasoning_quality"],
                now_iso(),
            ),
        )
        db.commit()

        updated_progress = db.execute(
            "SELECT * FROM subject_progress WHERE id = ?",
            (progress["id"],),
        ).fetchone()

    return {
        "is_correct": is_correct,
        "correct_index": question["correct_index"],
        "explanation": question["explanation"],
        "student_reason": reason,
        "socratic_feedback": socratic["feedback"],
        "socratic_question": socratic["follow_up_question"],
        "reasoning_quality": socratic["reasoning_quality"],
        "difficulty_before": difficulty_before,
        "difficulty_after": difficulty_after,
        "difficulty_changed": difficulty_before != difficulty_after,
        "progress": progress_payload(updated_progress, user),
    }


@app.post("/api/review-question")
def create_review_question(user: dict = Depends(get_current_user)) -> dict:
    with closing(connect_db()) as db:
        stats = daily_stats(db, user["id"])
        if not stats["review_unlocked"]:
            raise HTTPException(
                status_code=400,
                detail=f"오늘 정답 {stats['remaining_for_review']}개를 더 맞히면 종합 테스트가 열립니다.",
            )

        pending = find_unanswered_question(db, user["id"], "종합 복습", "review")
        if pending:
            return {
                "question": question_payload(pending),
                "daily": stats,
                "reused": True,
            }

        rows = correct_questions_for_review(db, user["id"])
        question_data = generate_review_question(user, rows)
        difficulty = question_data.get(
            "difficulty",
            expected_level(user["age"], user["school_level"], user["grade"]),
        )
        cursor = db.execute(
            """
            INSERT INTO questions
                (user_id, subject, mode, difficulty, title, passage, question,
                 options_json, correct_index, explanation, source, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                user["id"],
                "종합 복습",
                "review",
                difficulty,
                question_data["title"],
                question_data["passage"],
                question_data["question"],
                json.dumps(question_data["options"], ensure_ascii=False),
                question_data["correct_index"],
                question_data["explanation"],
                question_data["source"],
                now_iso(),
            ),
        )
        db.commit()

    return {
        "question": question_payload(
            {
                "id": cursor.lastrowid,
                "subject": "종합 복습",
                "mode": "review",
                "difficulty": difficulty,
                "title": question_data["title"],
                "passage": question_data["passage"],
                "question": question_data["question"],
                "options_json": json.dumps(question_data["options"], ensure_ascii=False),
                "source": question_data["source"],
                "created_at": now_iso(),
            }
        ),
        "daily": stats,
        "reused": False,
    }


@app.get("/api/progress")
def get_progress(user: dict = Depends(get_current_user)) -> dict:
    with closing(connect_db()) as db:
        rows = db.execute(
            """
            SELECT *
            FROM subject_progress
            WHERE user_id = ?
            ORDER BY updated_at DESC
            """,
            (user["id"],),
        ).fetchall()
        recent = db.execute(
            """
            SELECT
                answers.id,
                answers.created_at,
                answers.selected_index,
                answers.is_correct,
                answers.reason,
                answers.socratic_feedback,
                answers.socratic_question,
                answers.reasoning_quality,
                questions.subject,
                questions.mode,
                questions.title,
                questions.question,
                questions.options_json,
                questions.correct_index,
                questions.difficulty
            FROM answers
            JOIN questions ON questions.id = answers.question_id
            WHERE answers.user_id = ?
            ORDER BY answers.created_at DESC
            LIMIT 20
            """,
            (user["id"],),
        ).fetchall()
        stats = daily_stats(db, user["id"])

    return {
        "profile": public_user(user),
        "daily": stats,
        "subjects": [progress_payload(row, user) for row in rows],
        "recent_answers": [
            {
                "id": row["id"],
                "created_at": row["created_at"],
                "subject": row["subject"],
                "mode": row["mode"],
                "title": row["title"],
                "question": row["question"],
                "options": json.loads(row["options_json"]),
                "selected_index": row["selected_index"],
                "correct_index": row["correct_index"],
                "is_correct": bool(row["is_correct"]),
                "reason": row["reason"],
                "socratic_feedback": row["socratic_feedback"],
                "socratic_question": row["socratic_question"],
                "reasoning_quality": row["reasoning_quality"],
                "difficulty": row["difficulty"],
                "difficulty_label": level_label(row["difficulty"]),
            }
            for row in recent
        ],
    }


@app.get("/api/subjects")
def get_subjects(user: dict = Depends(get_current_user)) -> dict:
    with closing(connect_db()) as db:
        rows = db.execute(
            """
            SELECT subject
            FROM subject_progress
            WHERE user_id = ?
            ORDER BY updated_at DESC
            """,
            (user["id"],),
        ).fetchall()
        pending_rows = db.execute(
            """
            SELECT questions.subject, questions.mode, COUNT(*) AS pending_count
            FROM questions
            WHERE questions.user_id = ?
              AND NOT EXISTS (
                  SELECT 1
                  FROM answers
                  WHERE answers.question_id = questions.id
                    AND answers.user_id = questions.user_id
              )
            GROUP BY questions.subject, questions.mode
            """,
            (user["id"],),
        ).fetchall()
    saved = [row["subject"] for row in rows]
    presets = ["경제", "과학", "역사", "법", "환경", "인공지능", "금융", "의학"]
    pending_by_subject: dict[str, dict] = {}
    for row in pending_rows:
        item = pending_by_subject.setdefault(
            row["subject"],
            {"pending_count": 0, "pending_modes": []},
        )
        item["pending_count"] += row["pending_count"]
        item["pending_modes"].append(row["mode"])

    ordered_subjects = []
    for subject in [*saved, *pending_by_subject.keys(), *presets]:
        if subject not in ordered_subjects:
            ordered_subjects.append(subject)

    return {
        "subjects": saved,
        "presets": presets,
        "items": [
            {
                "subject": subject,
                "is_saved": subject in saved,
                "is_preset": subject in presets,
                "pending_count": pending_by_subject.get(subject, {}).get("pending_count", 0),
                "pending_modes": pending_by_subject.get(subject, {}).get("pending_modes", []),
            }
            for subject in ordered_subjects
        ],
    }


@app.get("/api/theory/today")
def get_today_theory(
    subject: str,
    user: dict = Depends(get_current_user),
) -> dict:
    clean_subject = normalize_subject(subject)
    with closing(connect_db()) as db:
        note = db.execute(
            """
            SELECT *
            FROM subject_theory_notes
            WHERE user_id = ? AND study_date = ? AND subject = ?
            """,
            (user["id"], today_text(), clean_subject),
        ).fetchone()
        stats = daily_subject_stats(db, user["id"], clean_subject)

    return {
        "date": today_text(),
        "subject": clean_subject,
        "exists": bool(note),
        "content": note["content"] if note else "",
        "source": note["source"] if note else None,
        "daily": stats,
    }


@app.post("/api/theory/today")
def create_today_theory(
    subject: str,
    user: dict = Depends(get_current_user),
) -> dict:
    clean_subject = normalize_subject(subject)
    with closing(connect_db()) as db:
        rows = answered_questions_for_today(db, user["id"], clean_subject)
        if not rows:
            raise HTTPException(status_code=400, detail=f"오늘 {clean_subject} 분야에서 푼 문제가 아직 없습니다.")

        generated = generate_theory_note(user, rows, clean_subject)
        existing = db.execute(
            """
            SELECT id
            FROM subject_theory_notes
            WHERE user_id = ? AND study_date = ? AND subject = ?
            """,
            (user["id"], today_text(), clean_subject),
        ).fetchone()
        if existing:
            db.execute(
                """
                UPDATE subject_theory_notes
                SET content = ?, source = ?, updated_at = ?
                WHERE id = ?
                """,
                (generated["content"], generated["source"], now_iso(), existing["id"]),
            )
        else:
            db.execute(
                """
                INSERT INTO subject_theory_notes
                    (user_id, study_date, subject, content, source, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    user["id"],
                    today_text(),
                    clean_subject,
                    generated["content"],
                    generated["source"],
                    now_iso(),
                    now_iso(),
                ),
            )
        db.commit()
        stats = daily_subject_stats(db, user["id"], clean_subject)

    return {
        "date": today_text(),
        "subject": clean_subject,
        "exists": True,
        "content": generated["content"],
        "source": generated["source"],
        "daily": stats,
    }


@app.get("/api/theory/today/download")
def download_today_theory(
    subject: str,
    user: dict = Depends(get_current_user),
) -> PlainTextResponse:
    clean_subject = normalize_subject(subject)
    with closing(connect_db()) as db:
        note = db.execute(
            """
            SELECT *
            FROM subject_theory_notes
            WHERE user_id = ? AND study_date = ? AND subject = ?
            """,
            (user["id"], today_text(), clean_subject),
        ).fetchone()
    if not note:
        raise HTTPException(status_code=404, detail=f"먼저 {clean_subject} 이론집을 만들어 주세요.")

    filename = f"theory-note-{clean_subject}-{today_text()}.txt"
    encoded_filename = quote(filename)
    return PlainTextResponse(
        note["content"],
        headers={
            "Content-Disposition": (
                f"attachment; filename=theory-note-{today_text()}.txt; "
                f"filename*=UTF-8''{encoded_filename}"
            )
        },
    )
