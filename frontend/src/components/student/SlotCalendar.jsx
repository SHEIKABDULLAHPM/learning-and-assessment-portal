import { useState, useMemo, useEffect } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";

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

  return (
    <div className="border border-gray-200 rounded-lg overflow-hidden">
      <div className="flex items-center justify-between px-3 py-2 bg-gray-50 border-b border-gray-200">
        <button
          type="button"
          onClick={goPrev}
          disabled={!canGoPrev}
          className="p-1 rounded hover:bg-gray-200 disabled:opacity-30 disabled:cursor-not-allowed"
        >
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span className="text-sm font-semibold text-gray-700">
          {MONTHS[viewMonth]} {viewYear}
        </span>
        <button
          type="button"
          onClick={goNext}
          disabled={!canGoNext}
          className="p-1 rounded hover:bg-gray-200 disabled:opacity-30 disabled:cursor-not-allowed"
        >
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>

      <div className="grid grid-cols-7 text-center text-xs font-medium text-gray-500 bg-gray-50 border-b border-gray-200">
        {DAYS.map((d) => (
          <div key={d} className="py-1.5">{d}</div>
        ))}
      </div>

      {weeks.map((week, wi) => (
        <div key={wi} className="grid grid-cols-7 text-center">
          {week.map((cell, ci) => {
            if (!cell) return <div key={ci} />;
            return (
              <button
                key={ci}
                type="button"
                onClick={() => {
                  if (!cell.disabled) onSelect(cell.dateStr);
                }}
                disabled={cell.disabled}
                className={`
                  py-2 text-sm relative transition-colors
                  ${cell.disabled ? "text-gray-300 cursor-not-allowed" : "hover:bg-green-50 cursor-pointer"}
                  ${cell.isSelected ? "bg-green-600 text-white hover:bg-green-700 font-semibold" : ""}
                  ${cell.isToday && !cell.isSelected ? "text-green-600 font-bold" : ""}
                `}
              >
                {cell.day}
                {cell.isToday && !cell.isSelected && (
                  <span className="absolute bottom-0.5 left-1/2 -translate-x-1/2 w-1 h-1 bg-green-500 rounded-full" />
                )}
                {cell.isSelected && (
                  <span className="absolute bottom-0.5 left-1/2 -translate-x-1/2 w-1 h-1 bg-white rounded-full" />
                )}
              </button>
            );
          })}
        </div>
      ))}

      <div className="px-3 py-2 border-t border-gray-200 bg-gray-50 flex gap-4 text-xs text-gray-500">
        <span className="flex items-center gap-1">
          <span className="w-3 h-3 rounded-sm bg-green-600 inline-block" /> Selected
        </span>
        <span className="flex items-center gap-1">
          <span className="w-3 h-3 rounded-sm border border-green-300 bg-green-50 inline-block" /> Available
        </span>
        <span className="flex items-center gap-1">
          <span className="w-3 h-3 rounded-sm bg-gray-100 inline-block" /> Unavailable
        </span>
        <span className="flex items-center gap-1">
          <span className="w-3 h-3 rounded-sm bg-green-100 border border-green-300 inline-block" /> Today
        </span>
      </div>
    </div>
  );
}
