import { useCallback, useEffect, useRef, useState } from "react";
import { useAuth } from "../../hooks/useAuth";
import { Terminal } from "@xterm/xterm";
import { FitAddon } from "@xterm/addon-fit";
import "@xterm/xterm/css/xterm.css";
import {
  Eraser,
  History,
  RotateCcw,
  Terminal as TerminalIcon,
  Trash2,
  Wifi,
  WifiOff,
} from "lucide-react";
import {
  startLinuxEnvironment,
  execLinuxCommand,
  getLinuxEnvironmentStatus,
} from "../../features/assessment/assessmentService";
import { cn } from "../../lib/utils";

const PROMPT = "$ ";
const HISTORY_KEY_PREFIX = "lap-linux-history-";
const HISTORY_CAP = 100;
const HISTORY_POPUP_CAP = 50;

const WELCOME_BANNER = [
  "\x1b[1;36mLINUX ASSESSMENT ENVIRONMENT\x1b[0m",
  "Each command runs in your isolated container (state persists between commands).",
  "Test your commands here, then paste the final answer into the panel below.",
  "",
  "\x1b[90m↑/↓  previous / next command    Ctrl+R  search history",
  "Ctrl+L / clear  clear screen          History ▾  re-run a past command\x1b[0m",
  "",
].join("\r\n");

const HELP_TEXT = [
  "Available actions:",
  "  <command>        run a shell command in your environment (e.g. ls, pwd, whoami)",
  "  ↑ / ↓            step through previous commands; ↓ at the end restores your draft",
  "  Ctrl+R           reverse-search your command history (Enter to run, Esc to cancel)",
  "  Ctrl+L / clear   clear the terminal screen (history is kept)",
  "  History ▾        open the command-history menu — click any entry to re-run it",
  "  help             show this help",
  "  Restart          reconnect the terminal (keeps your files and changes)",
  "",
].join("\r\n");

function errorMessage(err) {
  // Axios client-side timeout — the request is bounded, so this is a meaningful
  // "environment is slow / still starting" signal, not a silent hang.
  if (err?.code === "ECONNABORTED" && !err?.response) {
    return "Request timed out — the environment may still be starting; try again in a moment.";
  }
  return err?.response?.data?.message || err?.message || "Environment unavailable";
}

/**
 * LinuxTerminalPanel — interactive terminal for Linux/script assessment questions.
 *
 * The backend runs one isolated Docker container per (assessment, student)
 * (`LinuxEnvironmentService`); this panel talks to it through the `/api/linux-env`
 * endpoints. Shell state (cwd, exported variables) persists between commands.
 *
 * Editing features (local to this panel — the backend stays a single-command-per-line
 * API): Up/Down through command history, Ctrl+R reverse search, Ctrl+L / `clear` to
 * clear the screen, and a History menu that lets the student click any past command
 * to re-run it. Command history is persisted per assessment in localStorage, so it
 * survives navigation, refresh, and terminal reconnects. Output scrollback keeps
 * every previous command + output; a "Latest output" pill appears when you scroll up.
 *
 * The terminal is best-effort: if the environment is unreachable the student can
 * still write their answer in the ScriptAnswerPanel below. The panel does NOT stop
 * the environment on unmount or restart — your files and changes persist in the
 * container, because the "Verify Task" evaluation and the finish-time auto-grading
 * inspect the SAME container state. SecureAssessmentPage stops the environment
 * after the exam finishes and the backend sweeps stale containers, so the
 * container survives question navigation.
 */
export default function LinuxTerminalPanel({ assessmentId, fill = false }) {
  const { user } = useAuth();
  // The command history is scoped per student: on a shared machine the next
  // student would otherwise inherit (and could read) the previous student's
  // shell history.
  const historyScope = user?.userId ?? "anonymous";

  const containerRef = useRef(null);
  const termRef = useRef(null);
  const fitRef = useRef(null);
  const inputRef = useRef("");
  const busyRef = useRef(false);
  const statusRef = useRef("starting"); // starting | ready | error
  const bootRef = useRef(null);
  const runRef = useRef(null);
  const historyRef = useRef([]);
  const historyIndexRef = useRef(-1); // -1 = neutral, not navigating history
  const draftRef = useRef(""); // draft line saved when ↑ navigation starts
  const searchRef = useRef(null); // null | { query, index } while in Ctrl+R mode
  const atBottomRef = useRef(true);

  const [status, setStatus] = useState("starting");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [containerName, setContainerName] = useState(null);
  const [history, setHistory] = useState([]);
  const [showHistory, setShowHistory] = useState(false);
  const [scrolledAway, setScrolledAway] = useState(false);

  useEffect(() => {
    const historyKey = `${HISTORY_KEY_PREFIX}${historyScope}_${assessmentId}`;
    const loadHistory = () => {
      try {
        const parsed = JSON.parse(localStorage.getItem(historyKey));
        return Array.isArray(parsed) ? parsed.slice(-HISTORY_CAP) : [];
      } catch {
        return [];
      }
    };
    historyRef.current = loadHistory();
    setHistory(historyRef.current);

    const saveHistory = (next) => {
      const capped = next.slice(-HISTORY_CAP);
      historyRef.current = capped;
      setHistory(capped);
      try {
        localStorage.setItem(historyKey, JSON.stringify(capped));
      } catch {
        /* storage full/blocked — keep in-memory history only */
      }
    };

    const addHistory = (cmd) => {
      const c = cmd.trim();
      if (!c) return;
      const next = [...historyRef.current];
      if (next[next.length - 1] !== c) next.push(c);
      saveHistory(next);
    };

    const term = new Terminal({
      cursorBlink: true,
      fontSize: 13,
      lineHeight: 1.3,
      fontFamily:
        'ui-monospace, SFMono-Regular, Menlo, Consolas, "Liberation Mono", monospace',
      scrollback: 5000,
      convertEol: true,
      theme: {
        background: "#0b1220",
        foreground: "#e2e8f0",
        cursor: "#818cf8",
        selectionBackground: "#334155",
        black: "#0b1220",
        red: "#f87171",
        green: "#4ade80",
        yellow: "#facc15",
        blue: "#60a5fa",
        magenta: "#c084fc",
        cyan: "#22d3ee",
        white: "#e2e8f0",
        brightBlack: "#64748b",
        brightRed: "#fca5a5",
        brightGreen: "#86efac",
        brightYellow: "#fde047",
        brightBlue: "#93c5fd",
        brightMagenta: "#d8b4fe",
        brightCyan: "#67e8f9",
        brightWhite: "#f8fafc",
      },
    });
    const fit = new FitAddon();
    term.loadAddon(fit);
    term.open(containerRef.current);
    try {
      fit.fit();
    } catch {
      /* container not laid out yet — ResizeObserver will fit later */
    }
    termRef.current = term;
    fitRef.current = fit;
    term.write(WELCOME_BANNER);
    term.write("\r\n");

    const write = (text) => term.write(text);

    const redrawInput = () => {
      write(`\r\x1b[K${PROMPT}${inputRef.current}`);
    };

    const setPhase = (next) => {
      statusRef.current = next;
      setStatus(next);
    };

    // start() performs the fast /start request (non-blocking server-side) and then
    // polls GET /status until the container accepts commands; renderStartResult()
    // prints the outcome to the terminal.
    const waitUntilReady = async (maxAttempts = 30) => {
      for (let i = 0; i < maxAttempts; i++) {
        try {
          const s = await getLinuxEnvironmentStatus(assessmentId);
          if (s?.ready) return true;
        } catch {
          /* transient — keep polling */
        }
        await new Promise((resolve) => setTimeout(resolve, 2000));
      }
      return false;
    };

    const start = async () => {
      setPhase("starting");
      setError(null);
      try {
        const info = await startLinuxEnvironment(assessmentId);
        setContainerName(info?.containerName || null);
        const ready = info?.ready === true || (await waitUntilReady());
        if (!ready) {
          setPhase("error");
          const msg =
            "Environment is still starting — wait a moment, or use the Restart button.";
          setError(msg);
          return { ok: false, msg };
        }
        setPhase("ready");
        return { ok: true, info };
      } catch (err) {
        setPhase("error");
        const msg = errorMessage(err);
        setError(msg);
        return { ok: false, msg };
      }
    };

    const renderStartResult = async () => {
      const result = await start();
      if (result.ok) {
        write("\x1b[32m✓ Environment ready\x1b[0m");
        if (result.info?.user) write(`  (user: ${result.info.user})`);
        write("\r\n");
      } else {
        write(`\x1b[31m✗ ${result.msg}\x1b[0m\r\n`);
        write(
          "\x1b[33mYou can still write your answer in the panel below.\x1b[0m\r\n",
        );
      }
      write(PROMPT);
      term.focus();
    };

    const doStart = async () => {
      setContainerName(null);
      await renderStartResult();
    };

    const runCommand = async (raw, _retried = false) => {
      const cmd = raw.trim();
      if (!cmd) {
        write(PROMPT);
        return;
      }
      if (busyRef.current) {
        write("\r\n\x1b[33m… waiting for the previous command to finish\x1b[0m\r\n");
        return;
      }
      if (!_retried) addHistory(cmd);
      if (cmd === "clear") {
        write("\x1b[2J\x1b[3J\x1b[H");
        write(PROMPT);
        return;
      }
      if (cmd === "help") {
        write(HELP_TEXT);
        write(PROMPT);
        return;
      }
      if (statusRef.current === "starting") {
        write(
          "\r\n\x1b[33m… environment is still starting — try again in a moment\x1b[0m\r\n",
        );
        write(PROMPT);
        return;
      }
      if (statusRef.current === "error") {
        // Self-heal: a failed Docker start must not leave the terminal stuck.
        // Retry the bounded /start, then run the command if it comes back.
        write("\r\n\x1b[33m… environment unavailable — retrying start…\x1b[0m\r\n");
        const result = await start();
        if (!result.ok) {
          write(`\x1b[31m✗ ${result.msg}\x1b[0m\r\n`);
          write(
            "\x1b[33mYou can still write your answer in the panel below.\x1b[0m\r\n",
          );
          write(PROMPT);
          return;
        }
        write("\x1b[32m✓ Environment ready\x1b[0m\r\n");
      }
      busyRef.current = true;
      setBusy(true);
      let delegated = false;
      try {
        const res = await execLinuxCommand(assessmentId, cmd);
        if (res?.needsStart) {
          // Container was removed (cleanup/finish elsewhere). Startup is a
          // separate step — bring the environment back, then retry once.
          if (_retried) {
            write(
              "\r\n\x1b[33m… environment is not ready — run the command again\x1b[0m\r\n",
            );
            return;
          }
          write(
            "\r\n\x1b[33m… environment was not running — starting it…\x1b[0m\r\n",
          );
          const result = await start();
          if (!result.ok) {
            write(`\x1b[31m✗ ${result.msg}\x1b[0m\r\n`);
            write(
              "\x1b[33mYou can still write your answer in the panel below.\x1b[0m\r\n",
            );
            return;
          }
          write("\x1b[32m✓ Environment ready\x1b[0m\r\n");
          delegated = true;
          await runCommand(raw, true);
          return;
        }
        if (res?.output) write(res.output);
        if (res?.exitCode && res.exitCode !== 0) {
          write(`\x1b[31mexit code ${res.exitCode}\x1b[0m\r\n`);
        }
      } catch (err) {
        write(`\x1b[31m${errorMessage(err)}\x1b[0m\r\n`);
      } finally {
        if (!delegated) {
          busyRef.current = false;
          setBusy(false);
          write(PROMPT);
          term.focus();
        }
      }
    };
    runRef.current = runCommand;

    const findHistoryMatch = (query, fromIndex) => {
      for (let i = fromIndex; i >= 0; i--) {
        if (historyRef.current[i].includes(query)) {
          return { cmd: historyRef.current[i], idx: i };
        }
      }
      return null;
    };

    const renderSearchLine = () => {
      const s = searchRef.current;
      if (!s) return;
      const m = findHistoryMatch(s.query, s.index);
      write(
        `\r\x1b[K\x1b[36m(reverse-i-search)\x1b[0m\`${s.query}\x27: ${
          m ? m.cmd : ""
        }`,
      );
    };

    const navPrev = () => {
      if (historyRef.current.length === 0 || searchRef.current) return;
      if (historyIndexRef.current === -1) {
        draftRef.current = inputRef.current;
        historyIndexRef.current = historyRef.current.length - 1;
      } else if (historyIndexRef.current > 0) {
        historyIndexRef.current -= 1;
      } else {
        return;
      }
      inputRef.current = historyRef.current[historyIndexRef.current];
      redrawInput();
    };

    const navNext = () => {
      if (historyRef.current.length === 0 || searchRef.current) return;
      if (historyIndexRef.current === -1) return;
      if (historyIndexRef.current < historyRef.current.length - 1) {
        historyIndexRef.current += 1;
        inputRef.current = historyRef.current[historyIndexRef.current];
      } else {
        historyIndexRef.current = -1;
        inputRef.current = draftRef.current;
      }
      redrawInput();
    };

    const cancelSearch = () => {
      searchRef.current = null;
      write("\r\x1b[K");
      redrawInput();
    };

    const disposable = term.onData((data) => {
      // Reverse-search mode (Ctrl+R) has its own key handling.
      if (searchRef.current) {
        if (data === "\r") {
          const s = searchRef.current;
          searchRef.current = null;
          const m = findHistoryMatch(s.query, s.index);
          const cmd = m ? m.cmd : s.query;
          write("\r\n");
          write(`${PROMPT}${cmd}\r\n`);
          runCommand(cmd);
          return;
        }
        if (data === "\x12") {
          // Ctrl+R again — step further back through matches.
          const s = searchRef.current;
          const m = findHistoryMatch(s.query, s.index - 1);
          if (m) {
            searchRef.current = { query: s.query, index: m.idx };
            renderSearchLine();
          }
          return;
        }
        if (data === "\x7f") {
          const s = searchRef.current;
          const q = s.query.slice(0, -1);
          searchRef.current = { query: q, index: historyRef.current.length - 1 };
          renderSearchLine();
          return;
        }
        if (data === "\x03" || data === "\x1b") {
          cancelSearch();
          return;
        }
        if (data.length === 1 && data.charCodeAt(0) >= 32) {
          const s = searchRef.current;
          searchRef.current = {
            query: s.query + data,
            index: historyRef.current.length - 1,
          };
          renderSearchLine();
        }
        return;
      }

      // While a command is running the input line is not editable — only let
      // Ctrl+C print a visual break. Everything else is ignored.
      if (busyRef.current) {
        if (data === "\x03") write("^C");
        return;
      }

      if (data === "\r") {
        const cmd = inputRef.current;
        inputRef.current = "";
        historyIndexRef.current = -1;
        write("\r\n");
        runCommand(cmd);
        return;
      }
      if (data === "\x0c") {
        // Ctrl+L — clear the screen (scrollback kept out of the way too).
        write("\x1b[2J\x1b[3J\x1b[H");
        write(PROMPT);
        return;
      }
      if (data === "\x7f") {
        // Backspace
        if (inputRef.current.length > 0) {
          inputRef.current = inputRef.current.slice(0, -1);
          write("\b \b");
        }
        return;
      }
      if (data === "\x03") {
        // Ctrl+C — cancel the current input line
        inputRef.current = "";
        write("^C\r\n");
        write(PROMPT);
        return;
      }
      if (data === "\x15") {
        // Ctrl+U — clear the input line
        const len = inputRef.current.length;
        inputRef.current = "";
        if (len > 0) write("\b \b".repeat(Math.min(len, 200)));
        return;
      }
      if (data === "\x04" || data === "\x1a" || data === "\t") {
        // Ctrl+D / Ctrl+Z / Tab — ignore (single-command-per-line API)
        return;
      }
      if (data === "\x10") {
        // Ctrl+P — previous history entry (emacs binding)
        navPrev();
        return;
      }
      if (data === "\x0e") {
        // Ctrl+N — next history entry
        navNext();
        return;
      }
      if (data === "\x1b[A") {
        navPrev();
        return;
      }
      if (data === "\x1b[B") {
        navNext();
        return;
      }
      if (data.startsWith("\x1b")) return; // other escape sequences (arrows, etc.)
      if (data.length === 1 && data.charCodeAt(0) >= 32) {
        inputRef.current += data;
        write(data);
      }
    });

    const resizeObserver = new ResizeObserver(() => {
      try {
        fitRef.current?.fit();
      } catch {
        /* not visible */
      }
    });
    resizeObserver.observe(containerRef.current);

    // Track whether the viewport is pinned to the newest output. When the student
    // scrolls up, xterm stops auto-following; the "Latest output" pill brings them
    // back down (and it also confirms all previous output is reachable by scrolling).
    const scrollHandler = term.onScroll(() => {
      try {
        const buffer = term.buffer.active;
        const atBottom = buffer.viewportY >= buffer.baseY;
        atBottomRef.current = atBottom;
        setScrolledAway(!atBottom);
      } catch {
        /* buffer not ready */
      }
    });

    doStart();

    return () => {
      disposable.dispose();
      scrollHandler.dispose();
      resizeObserver.disconnect();
      bootRef.current = null;
      termRef.current = null;
      fitRef.current = null;
      term.dispose();
    };
  }, [assessmentId, historyScope]);

  const handleRestart = useCallback(async () => {
    const term = termRef.current;
    if (!term) return;
    busyRef.current = false;
    setBusy(false);
    inputRef.current = "";
    historyIndexRef.current = -1;
    searchRef.current = null;
    term.reset();
    term.write("\x1b[2J\x1b[3J\x1b[H");
    term.write(WELCOME_BANNER);
    term.write("\r\n");
    // Reconnect the terminal session WITHOUT destroying the container: the same
    // container's filesystem is what "Verify Task" and the finish-time auto-grading
    // inspect, so restarting must keep all student state (files, permissions,
    // processes) intact. The backend /start is idempotent — it reuses a running
    // container instead of creating a new one.
    await bootRef.current?.();
  }, []);

  const handleClearScreen = useCallback(() => {
    const term = termRef.current;
    if (!term) return;
    term.write("\x1b[2J\x1b[3J\x1b[H");
    term.write(PROMPT);
    term.focus();
  }, []);

  const scrollToLatest = useCallback(() => {
    const term = termRef.current;
    if (!term) return;
    term.scrollToBottom();
    atBottomRef.current = true;
    setScrolledAway(false);
    term.focus();
  }, []);

  const handleReRun = useCallback(
    (cmd) => {
      setShowHistory(false);
      const term = termRef.current;
      const run = runRef.current;
      if (!term || !run) return;
      busyRef.current = false;
      setBusy(false);
      term.write("\r\n");
      term.write(`${PROMPT}${cmd}\r\n`);
      run(cmd);
    },
    [],
  );

  const handleClearHistory = useCallback(() => {
    const historyKey = `${HISTORY_KEY_PREFIX}${historyScope}_${assessmentId}`;
    historyRef.current = [];
    setHistory([]);
    setShowHistory(false);
    try {
      localStorage.removeItem(historyKey);
    } catch {
      /* ignore */
    }
  }, [assessmentId, historyScope]);

  // Latest commands first, de-duplicated, capped for the popup.
  const popupHistory = [];
  const seen = new Set();
  for (let i = history.length - 1; i >= 0 && popupHistory.length < HISTORY_POPUP_CAP; i--) {
    const c = history[i];
    if (!seen.has(c)) {
      seen.add(c);
      popupHistory.push(c);
    }
  }

  const statusMeta =
    status === "ready"
      ? { label: "Available", dot: "bg-emerald-400", text: "text-emerald-300", Icon: Wifi }
      : status === "error"
        ? { label: "Unavailable", dot: "bg-red-400", text: "text-red-300", Icon: WifiOff }
        : { label: "Connecting…", dot: "bg-amber-400 animate-pulse", text: "text-amber-300", Icon: Wifi };

  const StatusIcon = statusMeta.Icon;

  return (
    <div
      className={cn(
        "flex flex-col bg-slate-950 border-b border-gray-200",
        fill ? "h-full min-h-0 overflow-hidden" : "shrink-0",
      )}
    >
      {/* Panel header */}
      <div className="flex items-center justify-between gap-2 px-3 py-2 bg-slate-900 border-b border-slate-800">
        <div className="flex items-center gap-2 min-w-0">
          <TerminalIcon className="h-4 w-4 text-emerald-400 shrink-0" />
          <span className="text-xs font-semibold text-slate-200 truncate">
            Linux Environment
          </span>
          {containerName && (
            <code className="hidden md:inline text-[10px] text-slate-500 truncate">
              {containerName}
            </code>
          )}
          <span
            className={`inline-flex shrink-0 items-center gap-1 text-[10px] font-medium ${statusMeta.text}`}
          >
            <StatusIcon className="h-3 w-3" />
            {statusMeta.label}
          </span>
        </div>
        <div className="flex items-center gap-1.5 shrink-0">
          <span className="hidden lg:inline text-[10px] text-slate-500">
            Commands run in an isolated container — final answer goes below
          </span>
          <button
            type="button"
            onClick={handleClearScreen}
            className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-[11px] font-semibold text-slate-300 bg-slate-800 border border-slate-700 rounded-lg hover:text-white hover:bg-slate-700 disabled:opacity-50 transition-colors"
            title="Clear the terminal screen (Ctrl+L)"
          >
            <Eraser className="h-3 w-3" />
            <span className="hidden sm:inline">Clear</span>
          </button>
          <div className="relative">
            <button
              type="button"
              onClick={() => setShowHistory((v) => !v)}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-[11px] font-semibold text-slate-300 bg-slate-800 border border-slate-700 rounded-lg hover:text-white hover:bg-slate-700 disabled:opacity-50 transition-colors"
              title="Open command history — click an entry to re-run it"
            >
              <History className="h-3 w-3" />
              <span className="hidden sm:inline">History</span>
              {history.length > 0 && (
                <span className="inline-flex items-center justify-center min-w-4 h-4 px-1 rounded-full bg-indigo-500/30 text-indigo-300 text-[9px] font-bold">
                  {Math.min(history.length, HISTORY_POPUP_CAP)}
                </span>
              )}
            </button>
            {showHistory && (
              <>
                <div
                  className="fixed inset-0 z-40"
                  onClick={() => setShowHistory(false)}
                />
                <div className="absolute right-0 top-full z-50 mt-1 w-80 max-w-[85vw] bg-slate-900 border border-slate-700 rounded-xl shadow-2xl overflow-hidden">
                  <div className="flex items-center justify-between px-3 py-2 bg-slate-800/70 border-b border-slate-700">
                    <span className="text-[11px] font-semibold text-slate-300">
                      Command history
                    </span>
                    <button
                      type="button"
                      onClick={handleClearHistory}
                      className="inline-flex items-center gap-1 text-[10px] text-slate-400 hover:text-red-400 transition-colors"
                      title="Clear saved history"
                    >
                      <Trash2 className="h-3 w-3" />
                      Clear
                    </button>
                  </div>
                  {popupHistory.length === 0 ? (
                    <div className="px-3 py-4 text-center text-[11px] text-slate-500">
                      No commands yet — type one in the terminal below.
                    </div>
                  ) : (
                    <ul className="max-h-56 overflow-y-auto py-1">
                      {popupHistory.map((cmd, idx) => (
                        <li key={`${idx}-${cmd}`}>
                          <button
                            type="button"
                            onClick={() => handleReRun(cmd)}
                            disabled={busy}
                            className="w-full text-left px-3 py-1.5 text-[11px] font-mono text-slate-300 hover:bg-indigo-500/20 hover:text-white disabled:opacity-40 transition-colors truncate"
                            title={`Re-run: ${cmd}`}
                          >
                            {cmd}
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </>
            )}
          </div>
          <button
            type="button"
            onClick={handleRestart}
            disabled={busy || status === "starting"}
            className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-[11px] font-semibold text-slate-300 bg-slate-800 border border-slate-700 rounded-lg hover:text-white hover:bg-slate-700 disabled:opacity-50 transition-colors"
            title="Reconnect the terminal — keeps your files and changes"
          >
            <RotateCcw className="h-3 w-3" />
            <span className="hidden sm:inline">Restart</span>
          </button>
        </div>
      </div>

      {/* Error hint */}
      {status === "error" && (
        <div className="px-3 py-1.5 bg-red-950/60 border-b border-red-900/40 text-[11px] text-red-300">
          {error} — the terminal needs the Docker-backed environment. You can still
          write your answer below.
        </div>
      )}

      {/* Terminal */}
      <div className={cn("relative", fill && "flex-1 min-h-0")}>
        <div
          ref={containerRef}
          className={cn("w-full px-1.5 py-1", fill ? "h-full min-h-0" : "h-64")}
        />
        {scrolledAway && (
          <button
            type="button"
            onClick={scrollToLatest}
            className="absolute bottom-2 right-2 inline-flex items-center gap-1 px-2 py-1 text-[10px] font-semibold text-emerald-300 bg-slate-800/95 border border-slate-600 rounded-lg shadow-lg hover:bg-slate-700 transition-colors"
            title="Jump to the latest output"
          >
            ⇣ Latest output
          </button>
        )}
      </div>
    </div>
  );
}
