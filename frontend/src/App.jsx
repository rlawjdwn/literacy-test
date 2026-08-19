import { useEffect, useState } from "react";
import {
  ArrowRight,
  BookOpen,
  Check,
  Download,
  FileText,
  LogOut,
  RefreshCw,
  Sparkles,
  Trophy,
  UserRound,
  X,
} from "lucide-react";
import { API_BASE, apiFetch } from "./api";

const EMPTY_AUTH = {
  username: "",
  password: "",
  name: "",
  age: 13,
  school_level: "middle",
  grade: 1,
};
const MIN_REASON_LENGTH = 5;

function App() {
  const [token, setToken] = useState(localStorage.getItem("edu_token") || "");
  const [user, setUser] = useState(null);
  const [authMode, setAuthMode] = useState("login");
  const [authForm, setAuthForm] = useState(EMPTY_AUTH);
  const [subject, setSubject] = useState("경제");
  const [mode, setMode] = useState("literacy");
  const [question, setQuestion] = useState(null);
  const [selectedIndex, setSelectedIndex] = useState(null);
  const [studentReason, setStudentReason] = useState("");
  const [answerResult, setAnswerResult] = useState(null);
  const [progress, setProgress] = useState(null);
  const [subjects, setSubjects] = useState([]);
  const [presets, setPresets] = useState([]);
  const [subjectItems, setSubjectItems] = useState([]);
  const [theory, setTheory] = useState({ exists: false, content: "" });
  const [loading, setLoading] = useState(false);
  const [questionLoading, setQuestionLoading] = useState(false);
  const [theoryLoading, setTheoryLoading] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!token) return;

    apiFetch("/api/me", { token })
      .then(async (data) => {
        setUser(data.user);
        if (!isApproved(data.user)) return;

        await refreshProgress(token);
        await loadTheory(token, subject);
        await loadPendingQuestion(token);
      })
      .catch(() => logout());
  }, [token]);

  async function refreshProgress(activeToken = token) {
    const [progressData, subjectData] = await Promise.all([
      apiFetch("/api/progress", { token: activeToken }),
      apiFetch("/api/subjects", { token: activeToken }),
    ]);
    setProgress(progressData);
    setSubjects(subjectData.subjects);
    setPresets(subjectData.presets);
    setSubjectItems(
      subjectData.items ||
        [...new Set([...(subjectData.subjects || []), ...(subjectData.presets || [])])].map(
          (item) => ({
            subject: item,
            pending_count: 0,
            pending_modes: [],
          })
        )
    );
  }

  async function loadTheory(activeToken = token, nextSubject = subject) {
    if (!nextSubject.trim()) return;
    const query = new URLSearchParams({ subject: nextSubject }).toString();
    const data = await apiFetch(`/api/theory/today?${query}`, { token: activeToken });
    setTheory(data);
  }

  async function loadPendingQuestion(activeToken = token, nextSubject, nextMode) {
    const params = new URLSearchParams();
    if (nextSubject) params.set("subject", nextSubject);
    if (nextMode) params.set("mode", nextMode);
    const query = params.toString();
    const data = await apiFetch(`/api/questions/pending${query ? `?${query}` : ""}`, {
      token: activeToken,
    });
    if (!data.exists) return;

    setQuestion(data.question);
    setSubject(data.question.subject);
    if (data.question.mode !== "review") {
      setMode(data.question.mode);
    }
    await loadTheory(activeToken, data.question.subject);
    setSelectedIndex(null);
    setStudentReason("");
    setAnswerResult(null);
    return data.question;
  }

  async function chooseSubject(nextSubject) {
    setSubject(nextSubject);
    setError("");
    await loadTheory(token, nextSubject);
    const pending = await loadPendingQuestion(token, nextSubject, mode);
    if (!pending) {
      setQuestion(null);
      setSelectedIndex(null);
      setStudentReason("");
      setAnswerResult(null);
    }
  }

  async function chooseMode(nextMode) {
    setMode(nextMode);
    setError("");
    const pending = await loadPendingQuestion(token, subject, nextMode);
    if (!pending) {
      setQuestion(null);
      setSelectedIndex(null);
      setStudentReason("");
      setAnswerResult(null);
    }
  }

  async function submitAuth(event) {
    event.preventDefault();
    setError("");
    setLoading(true);

    try {
      const path = authMode === "login" ? "/api/auth/login" : "/api/auth/register";
      const payload =
        authMode === "login"
          ? { username: authForm.username, password: authForm.password }
          : authForm;
      const data = await apiFetch(path, { method: "POST", body: payload });
      localStorage.setItem("edu_token", data.token);
      setToken(data.token);
      setUser(data.user);
      if (!isApproved(data.user)) {
        setError("");
        return;
      }
      await refreshProgress(data.token);
      await loadTheory(data.token, subject);
      await loadPendingQuestion(data.token);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  async function makeQuestion(nextSubject = subject) {
    setError("");
    setLoading(true);
    setQuestionLoading(true);
    setSelectedIndex(null);
    setStudentReason("");
    setAnswerResult(null);

    try {
      const data = await apiFetch("/api/questions", {
        token,
        method: "POST",
        body: { subject: nextSubject, mode },
      });
      setQuestion(data.question);
      setProgress((old) => ({ ...old, subjects: replaceSubject(old, data.progress) }));
      await refreshProgress();
    } catch (err) {
      setError(err.message);
      setQuestion(null);
    } finally {
      setLoading(false);
      setQuestionLoading(false);
    }
  }

  async function makeReviewQuestion() {
    setError("");
    setLoading(true);
    setQuestionLoading(true);
    setSelectedIndex(null);
    setStudentReason("");
    setAnswerResult(null);

    try {
      const data = await apiFetch("/api/review-question", {
        token,
        method: "POST",
      });
      setSubject("종합 복습");
      setQuestion(data.question);
      await refreshProgress();
    } catch (err) {
      setError(err.message);
      setQuestion(null);
    } finally {
      setLoading(false);
      setQuestionLoading(false);
    }
  }

  async function submitAnswer() {
    if (selectedIndex === null || !question) return;
    const reason = studentReason.trim();
    if (reason.length < MIN_REASON_LENGTH) {
      setError(`선택한 이유를 ${MIN_REASON_LENGTH}자 이상 적어주세요.`);
      return;
    }

    setError("");
    setLoading(true);
    try {
      const data = await apiFetch("/api/answers", {
        token,
        method: "POST",
        body: { question_id: question.id, selected_index: selectedIndex, reason },
      });
      setAnswerResult(data);
      await refreshProgress();
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  async function createTheory() {
    setError("");
    setTheoryLoading(true);
    try {
      const query = new URLSearchParams({ subject }).toString();
      const data = await apiFetch(`/api/theory/today?${query}`, {
        token,
        method: "POST",
      });
      setTheory(data);
      await refreshProgress();
    } catch (err) {
      setError(err.message);
    } finally {
      setTheoryLoading(false);
    }
  }

  async function downloadTheory() {
    setError("");
    try {
      const query = new URLSearchParams({ subject }).toString();
      const response = await fetch(`${API_BASE}/api/theory/today/download?${query}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!response.ok) {
        const message = await response.text();
        throw new Error(message || "다운로드하지 못했습니다.");
      }
      const blob = await response.blob();
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `theory-note-${subject}-${progress?.daily?.date || "today"}.txt`;
      link.click();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message);
    }
  }

  function logout() {
    localStorage.removeItem("edu_token");
    setToken("");
    setUser(null);
    setQuestion(null);
    setAnswerResult(null);
    setStudentReason("");
    setProgress(null);
    setSubjectItems([]);
  }

  function BrandHeader() {
    return (
      <div className="brand-row">
        <div className="brand-avatar" aria-hidden="true">
          <div className="socrates-face">
            <span className="socrates-hair" />
            <span className="socrates-eye left" />
            <span className="socrates-eye right" />
            <span className="socrates-nose" />
            <span className="socrates-beard" />
          </div>
        </div>
        <div className="brand-stack">
          <span className="brand-topline">소크라틱 에이전트</span>
          <strong className="brand-bottomline">생각하는 문해력 테스트</strong>
        </div>
      </div>
    );
  }

  if (!user) {
    return (
      <main className="auth-page">
        <section className="auth-panel">
          <BrandHeader />

          <div className="segmented">
            <button
              className={authMode === "login" ? "active" : ""}
              onClick={() => setAuthMode("login")}
              type="button"
            >
              로그인
            </button>
            <button
              className={authMode === "register" ? "active" : ""}
              onClick={() => setAuthMode("register")}
              type="button"
            >
              회원가입
            </button>
          </div>

          <form onSubmit={submitAuth} className="form-stack">
            {authMode === "register" && (
              <>
                <label>
                  이름
                  <input
                    value={authForm.name}
                    onChange={(e) => setAuthForm({ ...authForm, name: e.target.value })}
                    required
                  />
                </label>
                <div className="inline-fields">
                  <label>
                    나이
                    <input
                      type="number"
                      min="7"
                      max="19"
                      value={authForm.age}
                      onChange={(e) =>
                        setAuthForm({ ...authForm, age: Number(e.target.value) })
                      }
                      required
                    />
                  </label>
                  <label>
                    학교
                    <select
                      value={authForm.school_level}
                      onChange={(e) =>
                        setAuthForm({
                          ...authForm,
                          school_level: e.target.value,
                          grade: 1,
                        })
                      }
                    >
                      <option value="elementary">초등학교</option>
                      <option value="middle">중학교</option>
                      <option value="high">고등학교</option>
                    </select>
                  </label>
                  <label>
                    학년
                    <input
                      type="number"
                      min="1"
                      max={authForm.school_level === "elementary" ? 6 : 3}
                      value={authForm.grade}
                      onChange={(e) =>
                        setAuthForm({ ...authForm, grade: Number(e.target.value) })
                      }
                      required
                    />
                  </label>
                </div>
              </>
            )}

            <label>
              아이디
              <input
                value={authForm.username}
                onChange={(e) => setAuthForm({ ...authForm, username: e.target.value })}
                required
              />
            </label>
            <label>
              비밀번호
              <input
                type="password"
                value={authForm.password}
                onChange={(e) => setAuthForm({ ...authForm, password: e.target.value })}
                required
              />
            </label>

            {error && <p className="error">{error}</p>}

            <button className="primary-button" disabled={loading}>
              <UserRound size={18} />
              {loading ? "처리 중" : authMode === "login" ? "시작하기" : "계정 만들기"}
            </button>
          </form>
        </section>
      </main>
    );
  }

  if (!isApproved(user)) {
    return (
      <main className="auth-page">
        <section className="auth-panel">
          <BrandHeader />
          <div className="pending-box">
            <strong>{approvalTitle(user)}</strong>
            <p>{approvalMessage(user)}</p>
          </div>
          <button className="secondary-button full" onClick={logout} type="button">
            <LogOut size={18} />
            다른 계정으로 로그인
          </button>
        </section>
      </main>
    );
  }

  return (
    <main className="app-shell">
      <header className="topbar">
        <BrandHeader />
        <div className="user-pill">
          <span>{user.name}</span>
          <button onClick={logout} title="로그아웃" type="button">
            <LogOut size={18} />
          </button>
        </div>
      </header>

      <section className="status-band">
        <Metric
          label="기준 난이도"
          value={user.expected_label}
          detail={`${user.school_label} ${user.grade}학년`}
        />
        <Metric
          label="현재 분야 수"
          value={`${progress?.subjects?.length || 0}개`}
          detail="기록된 테스트"
        />
        <Metric
          label="최근 정답률"
          value={overallAccuracy(progress)}
          detail="전체 분야 기준"
        />
        <Metric
          label="오늘 정답"
          value={`${progress?.daily?.correct || 0}/${progress?.daily?.required_correct || 20}`}
          detail={
            progress?.daily?.review_unlocked
              ? "종합 테스트 가능"
              : `남은 정답 ${progress?.daily?.remaining_for_review ?? 20}개`
          }
        />
      </section>

      <section className="work-grid">
        <div className="tool-panel">
          <div className="panel-title">
            <Sparkles size={20} />
            <h2>문제 만들기</h2>
          </div>

          <label className="field-label">
            분야
            <input value={subject} onChange={(e) => setSubject(e.target.value)} />
          </label>

          <div className="chip-row">
            {subjectItems.slice(0, 12).map((item) => (
              <button
                key={item.subject}
                className={item.subject === subject ? "chip active" : "chip"}
                onClick={() => chooseSubject(item.subject)}
                type="button"
              >
                <span>{item.subject}</span>
                {item.pending_count > 0 && <em>이어서 {item.pending_count}</em>}
              </button>
            ))}
          </div>

          <div className="segmented">
            <button
              className={mode === "literacy" ? "active" : ""}
              onClick={() => chooseMode("literacy")}
              type="button"
            >
              문해력
            </button>
            <button
              className={mode === "term" ? "active" : ""}
              onClick={() => chooseMode("term")}
              type="button"
            >
              용어
            </button>
          </div>

          <button
            className="primary-button full"
            disabled={loading || !subject.trim()}
            onClick={() => makeQuestion(subject)}
            type="button"
          >
            <RefreshCw size={18} />
            {quizButtonText(loading, subjectItems, subject, mode)}
          </button>

          {selectedProgress(progress, subject) && (
            <LevelCard item={selectedProgress(progress, subject)} />
          )}
        </div>

        <QuizPanel
          question={question}
          selectedIndex={selectedIndex}
          setSelectedIndex={setSelectedIndex}
          answerResult={answerResult}
          studentReason={studentReason}
          setStudentReason={setStudentReason}
          submitAnswer={submitAnswer}
          onNextQuestion={
            question?.mode === "review" ? makeReviewQuestion : () => makeQuestion(question?.subject)
          }
          loading={loading}
          questionLoading={questionLoading}
          subject={subject}
          mode={mode}
        />
      </section>

      <section className="study-grid">
        <DailyMission
          daily={progress?.daily}
          loading={loading}
          onReview={makeReviewQuestion}
        />
        <TheoryPanel
          subject={subject}
          theory={theory}
          loading={theoryLoading}
          onCreate={createTheory}
          onDownload={downloadTheory}
        />
      </section>

      {error && <p className="error wide">{error}</p>}

      <section className="history-panel">
        <div className="panel-title">
          <Check size={20} />
          <h2>기록</h2>
        </div>
        <HistoryList items={progress?.recent_answers || []} />
      </section>
    </main>
  );
}

function replaceSubject(old, item) {
  const list = old?.subjects || [];
  const exists = list.some((subject) => subject.subject === item.subject);
  if (!exists) return [item, ...list];
  return list.map((subject) => (subject.subject === item.subject ? item : subject));
}

function isApproved(user) {
  return user?.is_approved || user?.status === "active";
}

function approvalTitle(user) {
  return user?.status === "blocked" ? "차단된 계정입니다." : "관리자 승인 대기 중입니다.";
}

function approvalMessage(user) {
  if (user?.status === "blocked") {
    return "이 계정은 현재 서비스를 사용할 수 없습니다.";
  }
  return "회원가입은 완료되었습니다. 관리자가 DB에서 계정을 승인하면 문제 풀이 기능을 사용할 수 있습니다.";
}

function selectedProgress(progress, subject) {
  return progress?.subjects?.find((item) => item.subject === subject);
}

function overallAccuracy(progress) {
  const subjects = progress?.subjects || [];
  const answered = subjects.reduce((sum, item) => sum + item.total_answered, 0);
  const correct = subjects.reduce((sum, item) => sum + item.total_correct, 0);
  if (!answered) return "없음";
  return `${Math.round((correct / answered) * 100)}%`;
}

function quizButtonText(loading, subjectItems, subject, mode) {
  if (loading) return "불러오는 중";

  const item = subjectItems.find((candidate) => candidate.subject === subject);
  const hasPending = item?.pending_modes?.includes(mode);
  return hasPending ? "이어서 풀기" : "문제 풀러가기";
}

function Metric({ label, value, detail }) {
  return (
    <article className="metric">
      <span>{label}</span>
      <strong>{value}</strong>
      <small>{detail}</small>
    </article>
  );
}

function DailyMission({ daily, loading, onReview }) {
  const correct = daily?.correct || 0;
  const required = daily?.required_correct || 20;
  const percent = Math.min(100, Math.round((correct / required) * 100));

  return (
    <article className="study-panel">
      <div className="panel-title">
        <Trophy size={20} />
        <h2>오늘 미션</h2>
      </div>
      <div className="mission-row">
        <strong>{correct}개 정답</strong>
        <span>{required}개 달성 시 종합 테스트</span>
      </div>
      <div className="progress-track">
        <div style={{ width: `${percent}%` }} />
      </div>
      <button
        className="secondary-button"
        disabled={loading || !daily?.review_unlocked}
        onClick={onReview}
        type="button"
      >
        <Trophy size={18} />
        {daily?.review_unlocked ? "종합 테스트 시작" : "아직 잠김"}
      </button>
    </article>
  );
}

function TheoryPanel({ subject, theory, loading, onCreate, onDownload }) {
  const answered = theory?.daily?.answered || 0;

  return (
    <article className="study-panel theory-panel">
      <div className="panel-title">
        <FileText size={20} />
        <h2>{subject} 이론집</h2>
      </div>
      <p className="theory-hint">
        오늘 {subject} 분야에서 푼 {answered}문제를 바탕으로 필요한 개념을 정리합니다.
      </p>
      <div className="theory-actions">
        <button
          className="secondary-button"
          disabled={loading || !answered}
          onClick={onCreate}
          type="button"
        >
          <FileText size={18} />
          {theory?.exists ? "이론집 다시 만들기" : "이론집 만들기"}
        </button>
        <button
          className="ghost-button"
          disabled={!theory?.exists}
          onClick={onDownload}
          type="button"
        >
          <Download size={18} />
          TXT 다운로드
        </button>
      </div>
      {theory?.content ? (
        <pre className="theory-note">{theory.content}</pre>
      ) : (
        <p className="empty-text">문제를 푼 뒤 이론집을 만들 수 있습니다.</p>
      )}
    </article>
  );
}

function LevelCard({ item }) {
  const directionClass = item.gap > 0 ? "up" : item.gap < 0 ? "down" : "same";
  return (
    <article className="level-card">
      <div>
        <span>현재 난이도</span>
        <strong>{item.current_label}</strong>
      </div>
      <p className={directionClass}>{item.comparison_message}</p>
      <small>
        {item.total_answered ? `정답률 ${item.accuracy}%` : "아직 풀이 기록 없음"}
      </small>
    </article>
  );
}

function QuizPanel({
  question,
  selectedIndex,
  setSelectedIndex,
  answerResult,
  studentReason,
  setStudentReason,
  submitAnswer,
  onNextQuestion,
  loading,
  questionLoading,
  subject,
  mode,
}) {
  if (questionLoading) {
    return <QuestionLoadingPanel subject={subject} mode={mode} />;
  }

  if (!question) {
    return (
      <div className="quiz-panel empty">
        <BookOpen size={36} />
        <h1>분야를 고르고 새 문제를 눌러주세요.</h1>
      </div>
    );
  }

  return (
    <div className="quiz-panel">
      <div className="question-head">
        <span>{question.subject}</span>
        <strong>{question.difficulty_label}</strong>
      </div>
      <h1>{question.title}</h1>
      <p className="passage">{question.passage}</p>
      <h2>{question.question}</h2>

      <div className="option-list">
        {question.options.map((option, index) => {
          const checked = selectedIndex === index;
          const solved = Boolean(answerResult);
          const correct = answerResult?.is_correct && answerResult.correct_index === index;
          const wrong = solved && checked && !correct;
          return (
            <button
              key={option}
              className={[
                "option",
                checked ? "selected" : "",
                correct && solved ? "correct" : "",
                wrong ? "wrong" : "",
              ].join(" ")}
              onClick={() => !solved && setSelectedIndex(index)}
              type="button"
            >
              <span>{index + 1}</span>
              {option}
            </button>
          );
        })}
      </div>

      <label className="reason-field">
        <span>내가 이렇게 생각한 이유</span>
        <textarea
          value={studentReason}
          disabled={Boolean(answerResult)}
          maxLength={800}
          onChange={(event) => setStudentReason(event.target.value)}
          placeholder="지문에서 어떤 말이나 근거를 보고 이 선택지를 골랐는지 적어보세요."
          rows={4}
        />
        {!answerResult && (
          <small>
            {studentReason.trim().length < MIN_REASON_LENGTH
              ? `제출하려면 ${MIN_REASON_LENGTH}자 이상 적어주세요.`
              : "좋아요. 이제 선택과 이유를 함께 제출할 수 있습니다."}
          </small>
        )}
      </label>

      {!answerResult ? (
        <button
          className="primary-button"
          disabled={selectedIndex === null || studentReason.trim().length < MIN_REASON_LENGTH || loading}
          onClick={submitAnswer}
          type="button"
        >
          <ArrowRight size={18} />
          제출
        </button>
      ) : (
        <article className={answerResult.is_correct ? "feedback correct" : "feedback wrong"}>
          {answerResult.is_correct ? <Check size={20} /> : <X size={20} />}
          <div>
            <strong>
              {answerResult.is_correct
                ? "맞췄습니다! 해설을 충분히 읽고 다음 문제로 넘어가세요."
                : "정답을 바로 외우기보다 한 번 더 생각해봅니다"}
            </strong>
            {answerResult.is_correct && <p>{answerResult.explanation}</p>}
            <div className="reason-review">
              <span>내 이유</span>
              <p>{answerResult.student_reason}</p>
            </div>
            <div className="socratic-card">
              <span>AI 피드백</span>
              <p>{answerResult.socratic_feedback}</p>
              <strong>생각해볼 질문</strong>
              <p>{answerResult.socratic_question}</p>
            </div>
            <small>{answerResult.progress.comparison_message}</small>
            <button
              className="secondary-button feedback-action"
              disabled={loading}
              onClick={onNextQuestion}
              type="button"
            >
              <RefreshCw size={18} />
              다음 문제 풀기
            </button>
          </div>
        </article>
      )}
    </div>
  );
}

function QuestionLoadingPanel({ subject, mode }) {
  const modeLabel = mode === "term" ? "용어" : "문해력";

  return (
    <div className="quiz-panel loading-panel">
      <div className="loading-orbit">
        <RefreshCw size={34} />
      </div>
      <span className="loading-chip">
        {subject} · {modeLabel}
      </span>
      <h1>다음 문제 만드는 중</h1>
      <p>방금 푼 기록과 난이도를 반영해서 겹치지 않는 문제를 준비하고 있습니다.</p>
      <div className="skeleton-stack" aria-hidden="true">
        <div className="skeleton-line wide" />
        <div className="skeleton-line" />
        <div className="skeleton-option" />
        <div className="skeleton-option" />
        <div className="skeleton-option" />
      </div>
      <div className="loading-dots" aria-hidden="true">
        <i />
        <i />
        <i />
      </div>
    </div>
  );
}

function HistoryList({ items }) {
  if (!items.length) {
    return <p className="empty-text">아직 저장된 풀이 기록이 없습니다.</p>;
  }

  return (
    <div className="history-list">
      {items.map((item) => (
        <article key={item.id} className="history-item">
          <div>
            <strong>{item.subject}</strong>
            <span>{item.difficulty_label}</span>
          </div>
          <div className="history-body">
            <p>{item.question}</p>
            {item.reason && <p className="history-reason">내 이유: {item.reason}</p>}
          </div>
          <small className={item.is_correct ? "up" : "down"}>
            {item.is_correct ? "정답" : "오답"}
          </small>
        </article>
      ))}
    </div>
  );
}

export default App;
