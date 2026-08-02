import { useState, useMemo, useEffect } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { cn } from "../../lib/utils";

const DAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
const MONTHS = [
  "January", "February", "March", "April", "May", "June",
  "July", "August", "September", "October", "November", "December",
];

function toLocalDateStr(year, month, day) {
  const mm = String(month + 1).padStart(2, "0");
  const dd = String(day).padStart(2, "0");
  return `${year}-${mm}-${dd}`;
}

function parseLocalDate(str) {
  if (!str) return null;
  const parts = str.split("-");
  if (parts.length !== 3) return null;
  return new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]));
}

function monthLabel(year, month) {
  return `${MONTHS[month]} ${year}`;
}

export default function SlotCalendar({ schedule, selectedDate, onSelect, disabled }) {
  const now = new Date();
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());

  const scheduleDates = useMemo(() => {
    const map = {};
    (schedule || []).forEach((day) => {
      map[day.date] = day;
    });
    return map;
  }, [schedule]);

  const initialMonth = useMemo(() => {
    const firstDate = schedule?.[0]?.date;
    if (firstDate) {
      const d = parseLocalDate(firstDate);
      if (d) return [d.getFullYear(), d.getMonth()];
    }
    return [today.getFullYear(), today.getMonth()];
  }, [schedule]);

  const [viewYear, setViewYear] = useState(initialMonth[0]);
  const [viewMonth, setViewMonth] = useState(initialMonth[1]);

  useEffect(() => {
    setViewYear(initialMonth[0]);
    setViewMonth(initialMonth[1]);
  }, [initialMonth[0], initialMonth[1]]);

  const weeks = useMemo(() => {
    const first = new Date(viewYear, viewMonth, 1);
    const last = new Date(viewYear, viewMonth + 1, 0);
    const startPad = first.getDay();
    const rows = [];

    let cells = [];
    for (let i = 0; i < startPad; i++) {
      cells.push(null);
    }

    for (let d = 1; d <= last.getDate(); d++) {
      const dateObj = new Date(viewYear, viewMonth, d);
      const dateStr = toLocalDateStr(viewYear, viewMonth, d);
      const isInSchedule = !!scheduleDates[dateStr];
      const isPast = dateObj < today;
      const isSelected = dateStr === selectedDate;
      const isToday = dateObj.getTime() === today.getTime();

      cells.push({
        day: d,
        dateStr,
        isInSchedule,
        isPast,
        isSelected,
        isToday,
        disabled: disabled || !isInSchedule || isPast,
      });

      if (cells.length === 7) {
        rows.push(cells);
        cells = [];
      }
    }

    if (cells.length > 0) {
      while (cells.length < 7) cells.push(null);
      rows.push(cells);
    }

    return rows;
  }, [viewYear, viewMonth, scheduleDates, selectedDate, today, disabled]);

  const canGoPrev = useMemo(() => {
    const firstDate = schedule?.[0]?.date;
    if (!firstDate) return false;
    const first = parseLocalDate(firstDate);
    if (!first) return false;
    const current = new Date(viewYear, viewMonth, 1);
    return current > first;
  }, [schedule, viewYear, viewMonth]);

  const canGoNext = useMemo(() => {
    const lastDate = schedule?.[schedule.length - 1]?.date;
    if (!lastDate) return false;
    const last = parseLocalDate(lastDate);
    if (!last) return false;
    const current = new Date(viewYear, viewMonth + 1, 0);
    return current < last;
  }, [schedule, viewYear, viewMonth]);

  const goPrev = () => {
    if (viewMonth === 0) {
      setViewYear(viewYear - 1);
      setViewMonth(11);
    } else {
      setViewMonth(viewMonth - 1);
    }
  };

  const goNext = () => {
    if (viewMonth === 11) {
      setViewYear(viewYear + 1);
      setViewMonth(0);
    } else {
      setViewMonth(viewMonth + 1);
    }
  };

  const headerBtn =
    "inline-flex items-center justify-center h-7 w-7 rounded-lg text-gray-600 hover:bg-white hover:text-gray-900 hover:shadow-sm disabled:opacity-30 disabled:cursor-not-allowed focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40 transition-all aria-disabled:hover:bg-transparent cursor-pointer disabled:hover:bg-transparent";

  return (
    <div className="border border-gray-200 rounded-xl overflow-hidden shadow-sm bg-white">
      <div className="flex items-center justify-between px-3 py-2 bg-slate-50 border-b border-gray-200">
        <button
          type="button"
          onClick={goPrev}
          disabled={!canGoPrev}
          aria-label="Previous month"
          aria-disabled={!canGoPrev}
          className={headerBtn}
        >
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span className="text-sm font-semibold text-gray-800 select-none">
          {monthLabel(viewYear, viewMonth)}
        </span>
        <button
          type="button"
          onClick={goNext}
          disabled={!canGoNext}
          aria-label="Next month"
          aria-disabled={!canGoNext}
          className={headerBtn}
        >
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>

      <div
        role="grid"
        aria-label={`Calendar for ${monthLabel(viewYear, viewMonth)}`}
        aria-multiselectable="false"
        className="px-3 pt-2 pb-3"
      >
        <div
          role="row"
          className="grid grid-cols-7 text-center"
          aria-label="Day names, Sunday through Saturday"
        >
          {DAYS.map((d) => (
            <div
              key={d}
              role="columnheader"
              className="py-1.5 text-[11px] font-semibold uppercase tracking-wide text-gray-400"
            >
              {d}
            </div>
          ))}
        </div>

        {weeks.map((week, wi) => (
          <div key={wi} role="row" className="grid grid-cols-7 text-center">
            {week.map((cell, ci) => {
              if (!cell) return <div key={ci} role="gridcell" />;
              return (
                <button
                  key={ci}
                  type="button"
                  role="gridcell"
                  aria-label={`${DAYS[(new Date(viewYear, viewMonth, cell.day)).getDay()]} ${cell.day} ${monthLabel(viewYear, viewMonth)}`}
                  aria-pressed={cell.isSelected}
                  aria-current={cell.isToday ? "date" : undefined}
                  aria-disabled={cell.disabled}
                  onClick={() => {
                    if (!cell.disabled) onSelect(cell.dateStr);
                  }}
                  disabled={cell.disabled}
                  className={cn(
                    "mx-auto my-0.5 flex h-8 w-8 items-center justify-center rounded-full text-[13px] transition-colors",
                    "focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40",
                    cell.disabled
                      ? "text-gray-300 cursor-not-allowed"
                      : "cursor-pointer hover:bg-indigo-50",
                    cell.isSelected
                      ? "bg-indigo-600 text-white font-semibold hover:bg-indigo-700 shadow-sm"
                      : cell.isToday
                        ? "text-indigo-700 font-bold relative"
                        : cell.isInSchedule
                          ? "font-medium text-gray-700 ring-1 ring-inset ring-indigo-200 bg-indigo-50/60"
                          : "text-gray-500"
                  )}
                >
                  {cell.day}
                  {cell.isToday && !cell.isSelected && (
                    <span className="absolute bottom-1 left-1/2 -translate-x-1/2 h-1 w-1 rounded-full bg-indigo-500" />
                  )}
                </button>
              );
            })}
          </div>
        ))}
      </div>

      <div className="px-3 py-2 border-t border-gray-200 bg-slate-50 flex flex-wrap gap-x-4 gap-y-1.5 text-[11px] text-gray-500">
        <span className="flex items-center gap-1.5">
          <span className="h-3 w-3 rounded-md bg-indigo-600 inline-block" /> Selected
        </span>
        <span className="flex items-center gap-1.5">
          <span className="h-3 w-3 rounded-md ring-1 ring-inset ring-indigo-300 bg-indigo-50 inline-block" /> Available
        </span>
        <span className="flex items-center gap-1.5">
          <span className="h-3 w-3 rounded-md bg-gray-100 border border-gray-200 inline-block" /> Unavailable
        </span>
      </div>
    </div>
  );
}