import { useState, useEffect, useEffectEvent, useMemo, useRef } from 'react';
import { useParams, Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Save, BookOpen,
  ListOrdered, MessageSquareCode
} from 'lucide-react';
import {
  getAssessment, updateAssessmentSettings, ASSESSMENT_STATUS,
  getAssessmentResultSettings, updateAssessmentResultSettings,
  getAssessmentCategoryCriteria, updateAssessmentCategoryCriteria,
  updateAssessmentSection,
} from '../../features/assessment/assessmentService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import toast from 'react-hot-toast';

// A blank section field means "inherit the assessment's value", which is how the
// backend reads a null section setting. Declared at module scope so the derived
// per-section memo does not depend on a function rebuilt on every render.
const isBlank = (v) => v === '' || v === null || v === undefined;
const numOf = (v) => (isBlank(v) ? null : Number(v));

// Display-only rounding. The backend keeps full precision internally and the
// authoritative figures always come back from it, so nothing on this page may
// feed a rounded number back into a calculation.
const fmtNumber = (value, digits = 2) => {
  const n = Number(value);
  if (value == null || !Number.isFinite(n)) return '—';
  const rounded = Math.round(n * (10 ** digits)) / (10 ** digits);
  return Number.isInteger(rounded) ? String(rounded) : rounded.toFixed(digits);
};

// Mirrors the server's 0-100 validation so the instructor gets immediate
// feedback; the server stays authoritative. Returns an error string or null —
// a blank value is NOT an error, it means "no criterion for this category".
function validateCategoryPercentage(raw) {
  if (isBlank(raw) || String(raw).trim() === '') return null;
  const pct = Number(raw);
  if (!Number.isFinite(pct)) return 'Enter a number between 0 and 100.';
  if (pct < 0 || pct > 100) return 'Must be between 0 and 100.';
  return null;
}

// Human label for a resolved question format. The backend resolves `questionFormat`
// per section (coding | mcq | linux), falling back to the assessment format only for
// legacy sections that configure neither. Anything unresolved is labelled neutrally
// rather than assumed to be coding: a section whose format cannot be resolved must not
// be shown as a code editor, because that is exactly the silent-mislabel bug the
// per-section resolver was introduced to fix.
const FORMAT_LABELS = { coding: 'Coding', mcq: 'MCQ', linux: 'Linux' };
const formatLabel = (fmt) => FORMAT_LABELS[fmt] || 'Unspecified format';

// Questions-per-attempt precedence: section config → assessment default (capped at
// the bank) → the whole bank. Extracted so the scoring memo stays readable.
function resolveEffectiveQPA(qpaConfig, assessmentQPA, bankSize) {
  if (qpaConfig != null && qpaConfig > 0) return qpaConfig;
  if (assessmentQPA != null && assessmentQPA > 0) return Math.min(assessmentQPA, bankSize);
  return bankSize;
}

// Bank-derived marks per question: a uniform bank reports that value, a mixed bank
// the rounded mean, an empty bank null (no basis for a number).
function resolveBankMarksPerQuestion(bankSize, bankMarks) {
  if (bankSize <= 0) return null;
  if (bankMarks.every((m) => m === bankMarks[0])) return bankMarks[0];
  const sum = bankMarks.reduce((a, b) => a + b, 0);
  return Math.round(sum / bankSize);
}

// Assessment-level format: only meaningful when every section agrees (see the
// mixed-format note at the call site). Returns null when nothing resolves.
function resolveAssessmentKind(assessment, sectionFormats) {
  const cat = (assessment?.category?.name || '').toLowerCase();
  const typ = (assessment?.type?.name || '').toLowerCase();
  const kindOf = (blob) => {
    if (blob.includes('mcq') || blob.includes('objective') || blob.includes('multiple choice')) return 'mcq';
    if (blob.includes('linux') || blob.includes('command line') || blob.includes('system administration')) return 'linux';
    return 'coding';
  };
  const declared = `${cat} ${typ}`.trim();
  // Only trust the assessment-level category when it actually names a format;
  // an assessment with no category must fall through to its sections instead of
  // silently defaulting to 'coding'.
  if (declared && (declared.includes('mcq') || declared.includes('objective')
    || declared.includes('multiple choice') || declared.includes('linux')
    || declared.includes('command line') || declared.includes('system administration'))) {
    return kindOf(declared);
  }
  if (sectionFormats.length === 1) return sectionFormats[0];
  return null;
}

// Per-section scoring, mirroring the backend scorer exactly (see the call-site
// comment for the rules). Pure: everything it reads arrives via parameters.
function computeSectionScoring(section, draft, bank, resultSettings) {
  const bankSize = bank.length;

  // Questions per Attempt: section config takes precedence, else assessment default, else all questions in section
  const effectiveQPA = resolveEffectiveQPA(
    numOf(draft.questionsPerAttempt), numOf(resultSettings.questionCount), bankSize);

  // Marks per Question: section config takes precedence, else derived from bank
  const bankMarks = bank.map((q) => Number(q?.marks) || 0);
  const bankMarksPerQuestion = resolveBankMarksPerQuestion(bankSize, bankMarks);
  const sectionMarksPerQuestion = numOf(draft.marksPerQuestion);
  const effectiveMarksPerQuestion = sectionMarksPerQuestion != null ? sectionMarksPerQuestion : bankMarksPerQuestion;

  // Total Marks = Questions per Attempt × Marks per Question (AUTO-CALCULATED, no manual override)
  const totalMarks = effectiveMarksPerQuestion != null && effectiveMarksPerQuestion > 0
    ? effectiveMarksPerQuestion * effectiveQPA
    : 0;

  // Negative marking: section config takes precedence, else assessment default
  const ownNeg = numOf(draft.negativeMarking);
  const negPct = ownNeg != null
    ? Math.max(0, Math.min(ownNeg, 100))
    : (Number(resultSettings.negativeMarking) || 0);
  const negativeMarkPerQuestion = effectiveMarksPerQuestion != null
    ? Math.round((effectiveMarksPerQuestion * negPct) / 100 * 100) / 100
    : 0;

  // Passing %: section config takes precedence, else assessment default
  const ownPass = numOf(draft.passMarks);
  const passPct = ownPass != null
    ? Math.max(0, Math.min(ownPass, 100))
    : (Number(resultSettings.passPercentage) || 0);
  const passingMarks = totalMarks > 0 ? Math.ceil((totalMarks * passPct) / 100) : 0;

  return {
    section,
    draft,
    questionCount: bankSize,
    questionsPerAttempt: effectiveQPA,
    marksPerQuestion: effectiveMarksPerQuestion,
    totalMarks,
    negativeMarkingPct: negPct,
    negativeMarkPerQuestion,
    passingMarks,
    passPct,
    passInherited: ownPass == null,
    negInherited: ownNeg == null,
  };
}

const ASSESSMENT_STATUS_PILL = { DRAFT: 'bg-gray-100 text-gray-600', SCHEDULED: 'bg-blue-100 text-blue-700' };
const FORMAT_PILL_CLASS = {
  mixed: 'bg-amber-100 text-amber-800',
  mcq: 'bg-purple-100 text-purple-700',
  linux: 'bg-emerald-100 text-emerald-700',
  coding: 'bg-blue-100 text-blue-700',
};

// ── Shared layout metrics ───────────────────────────────────────────────────
// Every field, read-only tile and card on this page is built from these five
// strings. Previously each block re-declared its own padding/typography, which
// is why an editable input and a computed "Total Marks" tile sitting in the same
// grid row were 8px apart vertically (p-3 vs py-2) and used different label
// weights — the grid looked misaligned. One source of truth makes an input and
// its computed counterpart exactly the same height.
const LABEL_CLASS = 'block text-xs font-medium text-gray-600 mb-1';
const INPUT_CLASS = 'w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent disabled:bg-gray-50 disabled:text-gray-500';
const HINT_CLASS = 'text-[11px] leading-4 text-gray-500 mt-1';
const CARD_CLASS = 'bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden';
const CARD_HEADER_CLASS = 'px-5 py-4 border-b border-gray-100 flex items-center gap-2';
const TILE_CLASS = 'rounded-xl border border-dashed border-gray-300 bg-gray-50 px-3 py-2';

// An editable field: label, control, and a hint line that is ALWAYS rendered
// (a non-breaking space when empty) so every row in a grid has the same height
// whether or not the field has help text.
function Field({ label, hint, children, htmlFor }) {
  return (
    <div className="min-w-0">
      <label className={LABEL_CLASS} htmlFor={htmlFor}>{label}</label>
      {children}
      <p className={HINT_CLASS}>{hint || '\u00A0'}</p>
    </div>
  );
}

// A computed, read-only value. Mirrors Field's metrics exactly (same label
// weight, same px-3 py-2 box, always a hint line) so it lines up with the
// editable fields beside it. The dashed border signals "derived, not entered".
function ComputedTile({ label, value, hint, tone = 'default' }) {
  const valueClass = tone === 'accent'
    ? 'text-base font-bold text-indigo-700'
    : 'text-base font-bold text-gray-900';
  return (
    <div className="min-w-0">
      <p className={LABEL_CLASS}>{label}</p>
      <div className={`flex items-center ${TILE_CLASS}`}>
        <span className={valueClass}>{value}</span>
      </div>
      <p className={HINT_CLASS}>{hint || '\u00A0'}</p>
    </div>
  );
}

export default function AssessmentSettingsPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { data: assessment, isLoading } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
  });

  // All marks criteria are stored as-is. Nullable fields stay '' (sent as null)
  // rather than being seeded with a made-up default — fabricating a value here
  // used to overwrite every question's real marks on unrelated saves. The
  // passing percentage is likewise left empty until the real setting arrives;
  // the form is disabled while loading so a guess can never be saved over the
  // instructor's configured criterion.
  const [resultSettings, setResultSettings] = useState({
    passPercentage: '',
    negativeMarking: 0,
    totalMarks: '',
    marksPerQuestion: '',
    partialCredit: '',
    questionCount: '',
    attemptLimit: '',
    resultVisibility: 'IMMEDIATE',
  });

  const { data: loadedResultSettings, isLoading: resultSettingsLoading } = useQuery({
    queryKey: ['assessment-result-settings', assessmentId],
    queryFn: () => getAssessmentResultSettings(assessmentId),
    enabled: !!assessmentId,
  });

  // ── Category passing criteria ─────────────────────────────────────────
  // Every category the paper actually uses gets its OWN passing percentage.
  // The PUT replaces the complete set, so an omitted category has its
  // criterion removed and falls back to "participates but never blocks".
  const [categoryDrafts, setCategoryDrafts] = useState({});
  const seededCategoriesRef = useRef(false);

  const {
    data: loadedCategoryCriteria,
    isLoading: categoryCriteriaLoading,
  } = useQuery({
    queryKey: ['assessment-category-criteria', assessmentId],
    queryFn: () => getAssessmentCategoryCriteria(assessmentId),
    enabled: !!assessmentId,
  });

  // The server prices each category (question count + maximum marks) with the
  // same precedence the scorer uses, so this page never re-derives the totals.
  const categoryRows = useMemo(
    () => (Array.isArray(loadedCategoryCriteria?.categories) ? loadedCategoryCriteria.categories : []),
    [loadedCategoryCriteria],
  );

  const hydrateCategoryDrafts = useEffectEvent((rows) => {
    const next = {};
    for (const row of rows) {
      next[row.categoryId] = {
        passingPercentage: row.passingPercentage != null ? String(row.passingPercentage) : '',
        required: row.required !== false,
      };
    }
    setCategoryDrafts(next);
    seededCategoriesRef.current = true;
  });

  // Seed once. Re-seeding on every refetch would discard whatever the
  // instructor is currently typing in the table.
  useEffect(() => {
    if (seededCategoriesRef.current || !loadedCategoryCriteria) return;
    hydrateCategoryDrafts(categoryRows);
  }, [loadedCategoryCriteria, categoryRows]);

  const setCategoryDraft = (categoryId, patch) => {
    setCategoryDrafts((prev) => ({ ...prev, [categoryId]: { ...prev[categoryId], ...patch } }));
  };

  // Category gating is on as soon as ONE required criterion exists — derived
  // from the drafts rather than the last response so the pill reflects what the
  // instructor is about to save.
  const categoryGatingEnabled = useMemo(
    () => categoryRows.some((row) => {
      const draft = categoryDrafts[row.categoryId];
      return draft
        && !isBlank(draft.passingPercentage)
        && String(draft.passingPercentage).trim() !== ''
        && draft.required !== false;
    }),
    [categoryRows, categoryDrafts],
  );


  // An assessment can hold several sections of DIFFERENT formats (coding + MCQ +
  // linux), so a single assessment-level "kind" is only meaningful when every
  // section agrees. CreateAssessmentPage deliberately no longer sets an
  // assessment-level category/type (the format belongs to each section), so the
  // sections themselves are the source of truth here.
  const sections = useMemo(
    () => (Array.isArray(assessment?.sections) ? assessment.sections : []),
    [assessment],
  );
  const sectionFormats = useMemo(
    () => [...new Set(sections.map((s) => s?.questionFormat).filter(Boolean))],
    [sections],
  );
  // A genuinely mixed paper: no single format can describe it, and the
  // assessment-level marks fields must not be used to overwrite its sections.
  const isMixedFormat = sectionFormats.length > 1;

  const assessmentKind = resolveAssessmentKind(assessment, sectionFormats);

  // ── Per-section scoring ────────────────────────────────────────────────
  // A sectioned assessment has one question bank PER SECTION, so its counts,
  // marks and limits must never be read from the whole assessment or from
  // another section. This mirrors the backend scorer exactly:
  //   drawn        = min(questionsPerAttempt, bank)   (else the whole bank)
  //   total marks  = maxMarks when configured, else the drawn questions' own marks
  //   pass %       = the section's passMarks when configured, else the assessment's
  //   negative     = the section's negativeMarking when configured, else the assessment's
  // Groups the same way the page already resolves a question to a format — by
  // section id, falling back to the section title — so a question is only ever
  // counted against the section that actually owns it.
  const questionsBySection = useMemo(() => {
    const list = Array.isArray(assessment?.questions) ? assessment.questions : [];
    const byTitle = new Map(sections.map((s) => [s.title, s.sectionId]));
    const banks = {};
    for (const s of sections) banks[s.sectionId] = [];
    let unassigned = 0;
    for (const q of list) {
      const sectionId = q?.section?.sectionId ?? q?.sectionId
        ?? (q?.sectionName ? byTitle.get(q.sectionName) ?? null : null);
      if (sectionId != null && banks[sectionId]) banks[sectionId].push(q);
      else unassigned += 1;
    }
    return { banks, unassigned };
  }, [assessment, sections]);

  // Draft state per section so editing one card can never touch another's values.
  // '' / null means "inherit the assessment value" and is sent back as null.
  const [sectionDrafts, setSectionDrafts] = useState({});
  const seededSectionsRef = useRef(new Set());

  useEffect(() => {
    if (!sections.length) return;
    const timer = window.setTimeout(() => {
      setSectionDrafts((prev) => {
        const next = { ...prev };
        let changed = false;
        for (const s of sections) {
          // Seed each section once. Re-seeding on every refetch would discard
          // whatever the instructor is currently typing in another card.
          if (seededSectionsRef.current.has(s.sectionId)) continue;
          next[s.sectionId] = {
            negativeMarking: s.negativeMarking ?? '',
            marksPerQuestion: s.marksPerQuestion ?? '',
            questionsPerAttempt: s.questionsPerAttempt ?? '',
            passMarks: s.passMarks ?? '',
            timeLimitMinutes: s.timeLimitMinutes ?? '',
            questionRandomizationEnabled: s.questionRandomizationEnabled ?? '',
            availableFrom: s.availableFrom ?? '',
            availableTo: s.availableTo ?? '',
          };
          seededSectionsRef.current.add(s.sectionId);
          changed = true;
        }
        return changed ? next : prev;
      });
    }, 0);
    return () => window.clearTimeout(timer);
  }, [sections]);

  const setSectionDraft = (sectionId, patch) => {
    setSectionDrafts((prev) => ({ ...prev, [sectionId]: { ...prev[sectionId], ...patch } }));
  };

  // Derived per-section scoring. `blank` means "inherit the assessment value",
  // matching the backend where a null section field falls back to the
  // assessment's own setting. The arithmetic lives in computeSectionScoring so
  // this memo only assembles each section's inputs.
  const sectionScoring = useMemo(() => sections.map((s) => computeSectionScoring(
    s,
    sectionDrafts[s.sectionId] ?? {},
    questionsBySection.banks[s.sectionId] ?? [],
    resultSettings,
  )), [sections, sectionDrafts, questionsBySection, resultSettings]);

  // Overall = sum of sections
  const overallScoring = useMemo(() => sectionScoring.reduce((acc, cur) => ({
    questionsInPool: acc.questionsInPool + cur.questionCount,
    questionsPerAttempt: acc.questionsPerAttempt + cur.questionsPerAttempt,
    maxMarks: acc.maxMarks + (cur.totalMarks || 0),
  }), { questionsInPool: 0, questionsPerAttempt: 0, maxMarks: 0 }), [sectionScoring]);

  // Passing criteria is a PERCENTAGE; the absolute passing marks are always derived
  // per section from that section's own total, never configured or stored
  // independently. Clamped here purely so the defaults card reports a sane value.
  const passPercentage = Math.max(0, Math.min(Number(resultSettings.passPercentage) || 0, 100));

  // Hydrate the result-settings form when the server copy arrives. Routed through
  // an effect event so the effect itself stays free of synchronous setState calls.
  const hydrateResultSettings = useEffectEvent((serverSettings) => {
    setResultSettings({
      // The API always returns the stored criterion, so no fallback guess is
      // needed here — mirroring it would hide a genuine "unset" behind 50.
      passPercentage: serverSettings.passMarks ?? '',
      negativeMarking: serverSettings.negativeMarking ?? 0,
      totalMarks: serverSettings.totalMarks ?? '',
      marksPerQuestion: serverSettings.marksPerQuestion ?? '',
      partialCredit: serverSettings.partialCredit ?? '',
      questionCount: serverSettings.questionCount ?? '',
      attemptLimit: serverSettings.attemptLimit ?? '',
      resultVisibility: serverSettings.resultVisibility || 'IMMEDIATE',
    });
  });
  useEffect(() => {
    if (loadedResultSettings) {
      hydrateResultSettings(loadedResultSettings);
    }
  }, [loadedResultSettings]);

  const [form, setForm] = useState({
    title: '',
    description: '',
    codeReviewCriteriaEnabled: false,
    codeReviewMinPercentage: '',
    codeReviewMaxPercentage: '',
  });

  useEffect(() => {
    if (assessment) {
      const timer = window.setTimeout(() => {
        setForm({
          title: assessment.title || '',
          description: assessment.description || '',
          codeReviewCriteriaEnabled: Boolean(assessment.codeReviewCriteriaEnabled),
          codeReviewMinPercentage: assessment.codeReviewMinPercentage != null ? assessment.codeReviewMinPercentage : '',
          codeReviewMaxPercentage: assessment.codeReviewMaxPercentage != null ? assessment.codeReviewMaxPercentage : '',
        });
      }, 0);
      return () => window.clearTimeout(timer);
    }
  }, [assessment]);

  const saveMutation = useMutation({
    mutationFn: (data) => updateAssessmentSettings(assessmentId, data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment', assessmentId] });
      toast.success('Assessment settings saved!');
      navigate('/instructor/assessments');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save settings');
    },
  });

  const saveResultSettingsMutation = useMutation({
    mutationFn: (data) => updateAssessmentResultSettings(assessmentId, data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['assessment-result-settings', assessmentId] });
      toast.success('Result settings saved!');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save result settings');
    },
  });

  const saveCategoryCriteriaMutation = useMutation({
    mutationFn: (criteria) => updateAssessmentCategoryCriteria(assessmentId, criteria),
    onSuccess: (saved) => {
      // Adopt the server's echo so the table shows exactly what was persisted —
      // the server normalises and is the authority on the stored criterion.
      if (saved && Array.isArray(saved.categories)) {
        const next = {};
        for (const row of saved.categories) {
          next[row.categoryId] = {
            passingPercentage: row.passingPercentage != null ? String(row.passingPercentage) : '',
            required: row.required !== false,
          };
        }
        setCategoryDrafts(next);
      }
      queryClient.invalidateQueries({ queryKey: ['assessment-category-criteria', assessmentId] });
      toast.success('Category passing criteria saved!');
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save category criteria');
    },
  });

  const saveSectionSettingsMutation = useMutation({
    mutationFn: ({ sectionId, payload }) => updateAssessmentSection(assessmentId, sectionId, payload),
    onSuccess: (saved, { sectionId }) => {
      // Adopt the server's echo so the card shows exactly what was persisted.
       setSectionDrafts((prev) => ({
         ...prev,
         [sectionId]: {
           ...prev[sectionId],
           negativeMarking: saved.negativeMarking ?? '',
           marksPerQuestion: saved.marksPerQuestion ?? '',
           questionsPerAttempt: saved.questionsPerAttempt ?? '',
           passMarks: saved.passMarks ?? '',
         },
       }));
      queryClient.invalidateQueries({ queryKey: ['assessment', assessmentId] });
      queryClient.invalidateQueries({ queryKey: ['assessment-sections', assessmentId] });
      toast.success(`Saved scoring for “${saved.title}”`);
    },
    onError: (err) => {
      toast.error(err.response?.data?.message || 'Failed to save section scoring');
    },
  });

  // The section settings endpoint applies the whole per-section settings payload
  // (null = inherit), so a scoring-only save must round-trip the settings it is
  // not changing. Otherwise saving one section's marks would silently clear its
  // time limit, randomisation flag and availability window.
  const buildSectionScoringPayload = (entry) => {
    const toNumOrNull = (v) => {
      if (isBlank(v) || v === '') return null;
      const n = Number(v);
      return Number.isFinite(n) ? n : null;
    };
     return {
       negativeMarking: toNumOrNull(entry.draft.negativeMarking),
       marksPerQuestion: toNumOrNull(entry.draft.marksPerQuestion),
       questionsPerAttempt: toNumOrNull(entry.draft.questionsPerAttempt),
       passMarks: toNumOrNull(entry.draft.passMarks),
       timeLimitMinutes: toNumOrNull(entry.draft.timeLimitMinutes),
       questionRandomizationEnabled: isBlank(entry.draft.questionRandomizationEnabled)
         ? null
         : Boolean(entry.draft.questionRandomizationEnabled),
       availableFrom: isBlank(entry.draft.availableFrom) ? null : entry.draft.availableFrom,
       availableTo: isBlank(entry.draft.availableTo) ? null : entry.draft.availableTo,
     };
  };

  const handleCategoryCriteriaSubmit = () => {
    // Never submit before the real criteria have loaded — an empty local table
    // would otherwise be sent as "remove every criterion".
    if (categoryCriteriaLoading) return;
    const payload = [];
    for (const row of categoryRows) {
      const draft = categoryDrafts[row.categoryId] ?? {};
      const error = validateCategoryPercentage(draft.passingPercentage);
      if (error) {
        toast.error(`${row.categoryName || 'Category'}: ${error}`);
        return;
      }
      // A blank percentage is an OMISSION: the server replaces the whole set,
      // so leaving it out is how the instructor removes a criterion.
      if (isBlank(draft.passingPercentage) || String(draft.passingPercentage).trim() === '') continue;
      payload.push({
        categoryId: row.categoryId,
        passingPercentage: Number(draft.passingPercentage),
        required: draft.required !== false,
      });
    }
    saveCategoryCriteriaMutation.mutate(payload);
  };

  const handleResultSettingsSubmit = (e) => {
    e.preventDefault();
    // Never submit before the real settings have loaded — the form fields start
    // empty precisely so no fabricated default can be written over the
    // instructor's configured values.
    if (resultSettingsLoading) return;
    const toNum = (v) => {
      const n = Number(v);
      return Number.isFinite(n) && n > 0 ? n : null;
    };
    // Partial Credit is the one optional number where 0 is a MEANINGFUL value
    // ("no partial credit"), so it must not be collapsed into null by toNum —
    // the backend treats a null here as "clear", which would have kept a stale
    // percentage in place instead of switching partial credit off.
    const partial = resultSettings.partialCredit === '' ? null : Number(resultSettings.partialCredit);
    // passMarks is the configured passing PERCENTAGE and is sent unchanged. The
    // absolute passing marks are derived on both sides from total × percentage,
    // so converting back from a rounded mark value here is what previously
    // corrupted the criterion (e.g. 47/79 re-entered as 59%).
    const payload = {
      passMarks: Math.round(passPercentage),
      negativeMarking: Number(resultSettings.negativeMarking) || 0,
      // Total Marks is DERIVED (Questions per Attempt × Marks per Question) and is
      // owned by each section's own card, so no manual total is ever sent here.
      // Sending one would make the backend spread it over EVERY section's
      // questions and rewrite their marks, which is exactly the destructive
      // cross-section overwrite the section-wise model exists to prevent.
      totalMarks: null,
      // Likewise the assessment-level per-question marks are no longer edited
      // here; the stored value is echoed back untouched (a null means "clear"
      // to the backend, which would silently discard real configuration).
      marksPerQuestion: loadedResultSettings?.marksPerQuestion ?? null,
      // Partial Credit IS edited on this page (Linux only), so it is sent.
      partialCredit: assessmentKind === 'linux' ? partial : (loadedResultSettings?.partialCredit ?? null),
      questionCount: toNum(resultSettings.questionCount),
      attemptLimit: toNum(resultSettings.attemptLimit),
      resultVisibility: resultSettings.resultVisibility,
    };
    saveResultSettingsMutation.mutate(payload);
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!form.title) {
      toast.error('Please fill in the title');
      return;
    }
    saveMutation.mutate({
      title: form.title,
      description: form.description,
      passMarks: Math.round(passPercentage),
      attemptLimit: resultSettings.attemptLimit !== '' ? Number(resultSettings.attemptLimit) : null,
      resultVisibility: resultSettings.resultVisibility,
      codeReviewCriteriaEnabled: Boolean(form.codeReviewCriteriaEnabled),
      codeReviewMinPercentage: form.codeReviewMinPercentage !== '' ? Number(form.codeReviewMinPercentage) : null,
      codeReviewMaxPercentage: form.codeReviewMaxPercentage !== '' ? Number(form.codeReviewMaxPercentage) : null,
    });
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading assessment settings..." className="h-64" />;
  }

  let saveDefaultsLabel = 'Save defaults';
  if (saveResultSettingsMutation.isPending) {
    saveDefaultsLabel = 'Saving…';
  } else if (resultSettingsLoading) {
    saveDefaultsLabel = 'Loading…';
  }

  return (
    <div className="pb-6">
      <PageHeader
        title="Assessment Settings"
        backTo="/instructor/assessments"
        backLabel="Back to Assessments"
        actions={
          <div className="flex items-center gap-2">
            <Link
              to={`/instructor/assessments/${assessmentId}/blueprint`}
              className="px-3 py-1.5 text-xs font-medium text-indigo-700 bg-indigo-50 border border-indigo-200 rounded-lg hover:bg-indigo-100"
            >
              Blueprint &amp; Attainment
            </Link>
            {assessment?.status && (
              <span className={`px-2.5 py-1 text-xs font-semibold rounded-full ${ASSESSMENT_STATUS_PILL[assessment.status] ?? 'bg-green-100 text-green-700'}`}>
                {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
              </span>
            )}
          </div>
        }
      >
        <div className="flex items-center gap-2">
          <BookOpen className="h-4 w-4 text-indigo-500" />
          <span className="text-gray-600">{assessment?.course?.title}</span>
        </div>
      </PageHeader>

      <form onSubmit={handleSubmit} className="space-y-6">
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-start">

          {/* ── Left column: Assessment Details + Scoring ── */}
          <div className="lg:col-span-2 space-y-6">
            <section className={CARD_CLASS}>
              <header className={CARD_HEADER_CLASS}>
                <BookOpen className="h-4 w-4 text-indigo-500" />
                <h2 className="text-sm font-semibold text-gray-900">Assessment Details</h2>
              </header>
              <div className="p-5 space-y-4">
                <Field label="Title *" htmlFor="assessment-title" hint="Shown to students and on booking confirmations.">
                  <input
                    id="assessment-title"
                    type="text"
                    value={form.title}
                    onChange={(e) => setForm({ ...form, title: e.target.value })}
                    className={INPUT_CLASS}
                    required
                  />
                </Field>
                <Field label="Description" htmlFor="assessment-description" hint="Optional context shown before the exam starts.">
                  <textarea
                    id="assessment-description"
                    value={form.description}
                    onChange={(e) => setForm({ ...form, description: e.target.value })}
                    className={`${INPUT_CLASS} h-20 resize-none`}
                  />
                </Field>
                <p className="rounded-lg border border-gray-200 bg-gray-50 px-3 py-2 text-xs leading-4 text-gray-500">
                  Schedule, duration, booking capacity and time windows are managed by the
                  Administrator via Booking Management. Instructors do not configure
                  booking slots.
                </p>
              </div>
            </section>

            <section className={CARD_CLASS}>
              <header className="px-5 py-4 border-b border-gray-100 flex items-center justify-between gap-3">
                <div>
                  <h2 className="text-sm font-semibold text-gray-900">Scoring</h2>
                  <p className="text-xs text-gray-500 mt-0.5">Marking, pass criteria and negative marking</p>
                </div>
                <span className={`px-2.5 py-1 text-xs font-semibold rounded-full ${FORMAT_PILL_CLASS[isMixedFormat ? 'mixed' : assessmentKind] ?? 'bg-gray-100 text-gray-700'}`}>
                  {isMixedFormat
                    ? `Mixed · ${sectionFormats.length} formats`
                    : formatLabel(assessmentKind)}
                </span>
              </header>
              <div className="p-5 space-y-4">
            {/* ── Multi-section paper: EVERY section is configured on its own.
                 The assessment-level values below are only the fallback a
                 section inherits while it has not set its own — they never
                 override a section, and no section ever reads another's
                 question count, marks or limits. ── */}
            {sections.length > 1 && (
              <div className="space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">Section Scoring</h3>
                  <span className="text-xs font-medium text-gray-500 tabular-nums">
                    {sections.length} sections
                  </span>
                </div>

                {sectionScoring.map((entry) => {
                  const { section: s, draft } = entry;
                  const fmt = s.questionFormat;
                  const fmtLabel = formatLabel(fmt);
                  const saving = saveSectionSettingsMutation.isPending
                    && saveSectionSettingsMutation.variables?.sectionId === s.sectionId;
                  const ids = {
                    mpq: `sec-${s.sectionId}-marks`,
                    qpa: `sec-${s.sectionId}-qpa`,
                    neg: `sec-${s.sectionId}-neg`,
                    pass: `sec-${s.sectionId}-pass`,
                  };
                  return (
                    <div key={s.sectionId} className="rounded-xl border border-gray-200 bg-white p-4 space-y-4">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2 min-w-0">
                          <p className="text-sm font-semibold text-gray-900 truncate">{s.title}</p>
                          <span className="shrink-0 text-[11px] font-medium px-2 py-0.5 rounded-full bg-gray-100 text-gray-600">
                            {fmtLabel}
                          </span>
                        </div>
                        <span className="shrink-0 text-xs text-gray-500 tabular-nums">
                          {entry.questionCount} in pool
                        </span>
                      </div>

                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-3">
                        <Field
                          label="Marks per Question"
                          htmlFor={ids.mpq}
                          hint={entry.questionCount === 0
                            ? 'No questions in this section'
                            : `Overrides the marks of this ${fmtLabel} section's questions`}
                        >
                          <input
                            id={ids.mpq}
                            type="number"
                            min="1"
                            placeholder={entry.marksPerQuestion != null ? String(entry.marksPerQuestion) : 'Question marks'}
                            value={draft.marksPerQuestion ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { marksPerQuestion: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <Field
                          label="Questions per Attempt"
                          htmlFor={ids.qpa}
                          hint={entry.questionsPerAttempt > 0
                            ? `${entry.questionsPerAttempt} drawn from this section's pool`
                            : 'All questions in this section'}
                        >
                          <input
                            id={ids.qpa}
                            type="number"
                            min="1"
                            placeholder="All questions"
                            value={draft.questionsPerAttempt ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { questionsPerAttempt: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <ComputedTile
                          label="Total Marks"
                          tone="accent"
                          value={entry.totalMarks > 0 ? entry.totalMarks : '—'}
                          hint={entry.totalMarks > 0
                            ? `${entry.questionsPerAttempt} × ${entry.marksPerQuestion ?? 0} = ${entry.totalMarks} marks`
                            : 'Set marks per question and questions per attempt'}
                        />
                        <Field
                          label="Negative Marking (%)"
                          htmlFor={ids.neg}
                          hint={entry.negativeMarkingPct > 0
                            ? `${entry.negativeMarkingPct}% = ${entry.negativeMarkPerQuestion} marks off per wrong answer`
                            : 'No negative marking'}
                        >
                          <input
                            id={ids.neg}
                            type="number"
                            min="0"
                            max="100"
                            step="0.25"
                            placeholder={`Inherit (${entry.negativeMarkingPct})`}
                            value={draft.negativeMarking ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { negativeMarking: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <Field
                          label="Passing Percentage"
                          htmlFor={ids.pass}
                          hint={entry.passInherited
                            ? `Inherits the assessment default (${entry.passPct}%)`
                            : 'Overrides the assessment default'}
                        >
                          <input
                            id={ids.pass}
                            type="number"
                            min="0"
                            max="100"
                            placeholder={`Inherit (${entry.passPct})`}
                            value={draft.passMarks ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { passMarks: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <ComputedTile
                          label="Passing Marks"
                          value={entry.totalMarks > 0 ? entry.passingMarks : '—'}
                          hint={entry.totalMarks > 0
                            ? `${entry.passingMarks} of ${entry.totalMarks} marks in this section`
                            : 'Set total marks to derive the threshold'}
                        />
                      </div>

                      <div className="flex flex-col-reverse gap-2 border-t border-gray-100 pt-3 sm:flex-row sm:items-center sm:justify-end">
                        <button
                          type="button"
                          onClick={() => saveSectionSettingsMutation.mutate({
                            sectionId: s.sectionId,
                            payload: buildSectionScoringPayload(entry),
                          })}
                          disabled={saving}
                          className="inline-flex items-center justify-center gap-1.5 rounded-lg px-3.5 py-2 text-xs font-medium text-white bg-indigo-600 hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 disabled:opacity-60"
                        >
                          <Save className="h-3.5 w-3.5" />
                          {saving ? 'Saving…' : `Save ${fmtLabel} scoring`}
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}

            {/* Overall is the sum of the sections above, exactly how the
                scorer builds the assessment total. Rendered for every section
                count so the summary a student is graded against is always
                visible, even for a single-section paper. */}
            <div className="rounded-xl border border-indigo-200 bg-indigo-50/60 p-4">
              <p className="text-sm font-semibold text-indigo-900">Overall Assessment</p>
              <p className="text-[11px] leading-4 text-indigo-700/70 mt-0.5">
                Summed from the section configuration — never entered directly.
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 mt-3">
                <ComputedTile
                  label="Total Questions in Pool"
                  value={overallScoring.questionsInPool}
                  hint="All questions across every section"
                />
                <ComputedTile
                  label="Total Questions per Attempt"
                  value={overallScoring.questionsPerAttempt}
                  hint="What one student is actually served"
                />
                <ComputedTile
                  label="Total Maximum Marks"
                  tone="accent"
                  value={overallScoring.maxMarks}
                  hint="Sum of each section's Total Marks"
                />
              </div>
              {questionsBySection.unassigned > 0 && (
                <p className="text-[11px] leading-4 text-amber-700 mt-3">
                  {questionsBySection.unassigned} question{questionsBySection.unassigned === 1 ? '' : 's'} in this
                  assessment {questionsBySection.unassigned === 1 ? 'is' : 'are'} not assigned to a section, so
                  {questionsBySection.unassigned === 1 ? ' it is' : ' they are'} excluded from these totals.
                </p>
              )}
            </div>

            {/* ── Category Passing Criteria ──────────────────────────────
                Each category is graded on its own aggregate marks and must be
                passed independently; a strong category never compensates for a
                weak one. Saving sends the COMPLETE set, so clearing a row
                removes that criterion and the paper falls back to the overall
                percentage rule above. */}
            <div className="rounded-xl border border-gray-200 bg-white p-4">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div className="min-w-0">
                  <p className="text-sm font-semibold text-gray-900">Category Passing Criteria</p>
                  <p className="text-[11px] leading-4 text-gray-500 mt-0.5">
                    Every required category must be passed on its own. Leave a percentage blank to
                    remove that criterion.
                  </p>
                </div>
                <span
                  className={`shrink-0 rounded-full px-2 py-0.5 text-[11px] font-medium ${
                    categoryGatingEnabled
                      ? 'bg-indigo-100 text-indigo-700'
                      : 'bg-gray-100 text-gray-600'
                  }`}
                >
                  {categoryGatingEnabled ? 'Category gating active' : 'Overall percentage applies'}
                </span>
              </div>

              {categoryCriteriaLoading ? (
                <p className="mt-3 text-[11px] text-gray-500">Loading category criteria…</p>
              ) : categoryRows.length === 0 ? (
                <p className="mt-3 rounded-lg border border-dashed border-gray-300 bg-gray-50 px-3 py-2 text-[11px] leading-4 text-gray-600">
                  This assessment&apos;s sections declare no category, so there is nothing to
                  threshold. Assign a category to each section to configure per-category passing
                  percentages.
                </p>
              ) : (
                <div className="mt-3 overflow-x-auto">
                  <table className="min-w-full text-sm">
                    <thead>
                      <tr className="text-left text-[11px] uppercase tracking-wide text-gray-500">
                        <th className="py-2 pr-3 font-medium">Category</th>
                        <th className="py-2 pr-3 font-medium">Questions</th>
                        <th className="py-2 pr-3 font-medium">Max marks</th>
                        <th className="py-2 pr-3 font-medium">Passing %</th>
                        <th className="py-2 pr-3 font-medium">Minimum marks</th>
                        <th className="py-2 font-medium">Required</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-gray-100">
                      {categoryRows.map((row) => {
                        const draft = categoryDrafts[row.categoryId] ?? {};
                        const error = validateCategoryPercentage(draft.passingPercentage);
                        const blank = isBlank(draft.passingPercentage)
                          || String(draft.passingPercentage).trim() === '';
                        const pct = Number(draft.passingPercentage);
                        const maxMarks = Number(row.maxMarks) || 0;
                        // Display-only derivation of the same figure the server
                        // computes for the response; the stored rule stays the %.
                        const minimumMarks = !blank && Number.isFinite(pct) && !error && maxMarks > 0
                          ? fmtNumber((maxMarks * pct) / 100)
                          : '—';
                        const inputId = `category-pass-${row.categoryId}`;
                        const requiredId = `category-req-${row.categoryId}`;
                        return (
                          <tr key={row.categoryId} className="align-top">
                            <td className="py-2.5 pr-3 font-medium text-gray-900">
                              {row.categoryName || `Category ${row.categoryId}`}
                            </td>
                            <td className="py-2.5 pr-3 tabular-nums text-gray-600">
                              {row.questionCount ?? 0}
                            </td>
                            <td className="py-2.5 pr-3 tabular-nums text-gray-600">
                              {fmtNumber(row.maxMarks)}
                            </td>
                            <td className="py-2.5 pr-3">
                              <input
                                id={inputId}
                                type="number"
                                min="0"
                                max="100"
                                step="0.5"
                                placeholder="No criterion"
                                aria-invalid={error ? 'true' : 'false'}
                                aria-describedby={error ? `${inputId}-error` : undefined}
                                value={draft.passingPercentage ?? ''}
                                onChange={(e) => setCategoryDraft(row.categoryId, {
                                  passingPercentage: e.target.value,
                                })}
                                className={`${INPUT_CLASS} max-w-[7.5rem] ${
                                  error ? 'border-rose-400 focus:ring-rose-500' : ''
                                }`}
                              />
                              {error && (
                                <p id={`${inputId}-error`} className="mt-1 text-[11px] text-rose-600">
                                  {error}
                                </p>
                              )}
                            </td>
                            <td className="py-2.5 pr-3 tabular-nums text-gray-600">
                              {blank ? '—' : `${minimumMarks} / ${fmtNumber(row.maxMarks)}`}
                            </td>
                            <td className="py-2.5">
                              <input
                                id={requiredId}
                                type="checkbox"
                                checked={draft.required !== false}
                                disabled={blank}
                                onChange={(e) => setCategoryDraft(row.categoryId, {
                                  required: e.target.checked,
                                })}
                                className="h-4 w-4 rounded border-gray-300 text-indigo-600 focus:ring-indigo-500 disabled:opacity-50"
                              />
                              <label htmlFor={requiredId} className="ml-2 text-[11px] text-gray-600">
                                Blocks the paper
                              </label>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              )}

              <div className="mt-3 flex flex-col-reverse gap-2 border-t border-gray-100 pt-3 sm:flex-row sm:items-center sm:justify-between">
                <p className="text-[11px] leading-4 text-gray-500">
                  Minimum marks are derived from each category&apos;s own maximum — never entered
                  directly.
                </p>
                <button
                  type="button"
                  onClick={handleCategoryCriteriaSubmit}
                  disabled={saveCategoryCriteriaMutation.isPending
                    || categoryCriteriaLoading
                    || categoryRows.length === 0}
                  className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-gray-300 bg-white px-3.5 py-2 text-xs font-medium text-gray-700 hover:bg-gray-50 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 disabled:opacity-60"
                >
                  <Save className="h-3.5 w-3.5" />
                  {saveCategoryCriteriaMutation.isPending ? 'Saving…' : 'Save category criteria'}
                </button>
              </div>
            </div>

            {/* The assessment-level values are only the fallback a section
                inherits while its own value is blank, and they are saved from
                inside the card they belong to rather than from an orphan
                button elsewhere on the page. */}
            <div className="rounded-xl border border-gray-200 bg-gray-50/70 p-4">
              <p className="text-xs font-semibold text-gray-700 uppercase tracking-wide">
                Assessment defaults
              </p>
              <p className="text-[11px] leading-4 text-gray-500 mt-0.5">
                Applied to a section only while that section's own value is blank.
              </p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-3 mt-3">
                <Field
                  label="Default Passing Percentage"
                  htmlFor="default-pass-pct"
                  hint={`Sections without their own use ${passPercentage}%`}
                >
                  <input
                    id="default-pass-pct"
                    type="number"
                    min="0"
                    max="100"
                    value={resultSettings.passPercentage}
                    onChange={(e) => setResultSettings({
                      ...resultSettings,
                      passPercentage: Math.max(0, Math.min(Number(e.target.value) || 0, 100)),
                    })}
                    className={INPUT_CLASS}
                  />
                </Field>
                <Field
                  label="Default Negative Marking (%)"
                  htmlFor="default-neg"
                  hint={`Sections without their own use ${resultSettings.negativeMarking || 0}%`}
                >
                  <input
                    id="default-neg"
                    type="number"
                    min="0"
                    max="100"
                    step="0.25"
                    value={resultSettings.negativeMarking}
                    onChange={(e) => setResultSettings({
                      ...resultSettings,
                      negativeMarking: Math.max(0, Math.min(Number(e.target.value), 100)),
                    })}
                    className={INPUT_CLASS}
                  />
                </Field>
                {assessmentKind === 'linux' && (
                  <Field
                    label="Partial Credit (marks)"
                    htmlFor="default-partial"
                    hint="Marks for a PARTIAL Linux result (0 = none)"
                  >
                    <input
                      id="default-partial"
                      type="number"
                      min="0"
                      value={resultSettings.partialCredit}
                      onChange={(e) => setResultSettings({ ...resultSettings, partialCredit: e.target.value })}
                      className={INPUT_CLASS}
                    />
                  </Field>
                )}
              </div>
              <div className="flex flex-col-reverse gap-2 border-t border-gray-200/70 pt-3 mt-1 sm:flex-row sm:items-center sm:justify-end">
                <button
                  type="button"
                  onClick={handleResultSettingsSubmit}
                  disabled={saveResultSettingsMutation.isPending || resultSettingsLoading}
                  className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-gray-300 bg-white px-3.5 py-2 text-xs font-medium text-gray-700 hover:bg-gray-50 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 disabled:opacity-60"
                >
                  {saveDefaultsLabel}
                </button>
              </div>
            </div>

            {/* ── Single-section paper: one section, configured exactly like the
                 cards above (same fields, same grid, same read-only tiles). Linux's
                 Partial Credit is an ASSESSMENT-level setting, so it lives in the
                 Assessment defaults card below rather than here. ── */}
            {sections.length === 1 && (
              <div className="space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="text-sm font-semibold text-gray-700 uppercase tracking-wide">Section Scoring</h3>
                  <span className="text-xs text-gray-500 tabular-nums">
                    {sectionScoring[0]?.questionCount ?? 0} in pool
                  </span>
                </div>
                {sectionScoring.map((entry) => {
                  const { section: s, draft } = entry;
                  const fmtLabel = formatLabel(s.questionFormat);
                  const saving = saveSectionSettingsMutation.isPending
                    && saveSectionSettingsMutation.variables?.sectionId === s.sectionId;
                  const ids = {
                    mpq: `sec-${s.sectionId}-marks`,
                    qpa: `sec-${s.sectionId}-qpa`,
                    neg: `sec-${s.sectionId}-neg`,
                    pass: `sec-${s.sectionId}-pass`,
                  };
                  return (
                    <div key={s.sectionId} className="rounded-xl border border-gray-200 bg-white p-4 space-y-4">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex items-center gap-2 min-w-0">
                          <p className="text-sm font-semibold text-gray-900 truncate">{s.title}</p>
                          <span className="shrink-0 text-[11px] font-medium px-2 py-0.5 rounded-full bg-gray-100 text-gray-600">
                            {fmtLabel}
                          </span>
                        </div>
                      </div>

                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-4 gap-y-3">
                        <Field
                          label="Marks per Question"
                          htmlFor={ids.mpq}
                          hint={entry.questionCount === 0
                            ? 'No questions in this section'
                            : `Overrides the marks of this ${fmtLabel} section's questions`}
                        >
                          <input
                            id={ids.mpq}
                            type="number"
                            min="1"
                            placeholder={entry.marksPerQuestion != null ? String(entry.marksPerQuestion) : 'Question marks'}
                            value={draft.marksPerQuestion ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { marksPerQuestion: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <Field
                          label="Questions per Attempt"
                          htmlFor={ids.qpa}
                          hint={entry.questionsPerAttempt > 0
                            ? `${entry.questionsPerAttempt} drawn from this section's pool`
                            : 'All questions in this section'}
                        >
                          <input
                            id={ids.qpa}
                            type="number"
                            min="1"
                            placeholder="All questions"
                            value={draft.questionsPerAttempt ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { questionsPerAttempt: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <ComputedTile
                          label="Total Marks"
                          tone="accent"
                          value={entry.totalMarks > 0 ? entry.totalMarks : '—'}
                          hint={entry.totalMarks > 0
                            ? `${entry.questionsPerAttempt} × ${entry.marksPerQuestion ?? 0} = ${entry.totalMarks} marks`
                            : 'Set marks per question and questions per attempt'}
                        />
                        <Field
                          label="Negative Marking (%)"
                          htmlFor={ids.neg}
                          hint={entry.negativeMarkingPct > 0
                            ? `${entry.negativeMarkingPct}% = ${entry.negativeMarkPerQuestion} marks off per wrong answer`
                            : 'No negative marking'}
                        >
                          <input
                            id={ids.neg}
                            type="number"
                            min="0"
                            max="100"
                            step="0.25"
                            placeholder={`Inherit (${entry.negativeMarkingPct})`}
                            value={draft.negativeMarking ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { negativeMarking: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <Field
                          label="Passing Percentage"
                          htmlFor={ids.pass}
                          hint={entry.passInherited
                            ? `Inherits the assessment default (${entry.passPct}%)`
                            : 'Overrides the assessment default'}
                        >
                          <input
                            id={ids.pass}
                            type="number"
                            min="0"
                            max="100"
                            placeholder={`Inherit (${entry.passPct})`}
                            value={draft.passMarks ?? ''}
                            onChange={(e) => setSectionDraft(s.sectionId, { passMarks: e.target.value })}
                            className={INPUT_CLASS}
                          />
                        </Field>
                        <ComputedTile
                          label="Passing Marks"
                          value={entry.totalMarks > 0 ? entry.passingMarks : '—'}
                          hint={entry.totalMarks > 0
                            ? `${entry.passingMarks} of ${entry.totalMarks} marks in this section`
                            : 'Set total marks to derive the threshold'}
                        />
                      </div>

                      <div className="flex flex-col-reverse gap-2 border-t border-gray-100 pt-3 sm:flex-row sm:items-center sm:justify-end">
                        <button
                          type="button"
                          onClick={() => saveSectionSettingsMutation.mutate({
                            sectionId: s.sectionId,
                            payload: buildSectionScoringPayload(entry),
                          })}
                          disabled={saving}
                          className="inline-flex items-center justify-center gap-1.5 rounded-lg px-3.5 py-2 text-xs font-medium text-white bg-indigo-600 hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 disabled:opacity-60"
                        >
                          <Save className="h-3.5 w-3.5" />
                          {saving ? 'Saving…' : `Save ${fmtLabel} scoring`}
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}

            {/* A legacy paper with no section row at all cannot be scored: there is
                nothing to attach a per-section rule to. Say so instead of falling
                back to a second, divergent assessment-level scoring form. */}
            {sections.length === 0 && (
              <p className="text-sm text-gray-500">
                This assessment has no sections yet. Add one from the section manager to configure its scoring.
              </p>
            )}

            </div>
            </section>
          </div>

{/* ── Right column: Attempts & Result Settings ── */}
          <div className="space-y-6">
            <section className={CARD_CLASS}>
              <header className={CARD_HEADER_CLASS}>
                <ListOrdered className="h-4 w-4 text-indigo-500" />
                <h2 className="text-sm font-semibold text-gray-900">Attempts &amp; Result</h2>
              </header>
              <div className="p-5 space-y-4">
                <Field
                  label="Attempt Limit"
                  htmlFor="attempt-limit"
                  hint="Applies to the whole assessment. Leave empty for unlimited."
                >
                  <input
                    id="attempt-limit"
                    type="number"
                    min="1"
                    placeholder="Unlimited"
                    value={resultSettings.attemptLimit}
                    onChange={(e) => setResultSettings({ ...resultSettings, attemptLimit: e.target.value })}
                    className={INPUT_CLASS}
                  />
                </Field>
                <Field
                  label="Correction Mode"
                  htmlFor="correction-mode"
                  hint="Manual keeps the result Pending until you issue a verdict."
                >
                  <select
                    id="correction-mode"
                    value={resultSettings.resultVisibility}
                    onChange={(e) => setResultSettings({ ...resultSettings, resultVisibility: e.target.value })}
                    className={`${INPUT_CLASS} bg-white`}
                  >
                    <option value="IMMEDIATE">Automatic — grade right after submission</option>
                    <option value="MANUAL">Manual — instructor issues a verdict</option>
                  </select>
                </Field>
              </div>
            </section>

            {/* ── Code Review Criteria Setup Card ── */}
            <section className={CARD_CLASS}>
              <header className={CARD_HEADER_CLASS}>
                <MessageSquareCode className="h-4 w-4 text-indigo-600 shrink-0" />
                <div>
                  <h2 className="text-sm font-semibold text-gray-900">Code Review Criteria</h2>
                  <p className="text-[11px] text-gray-500">Evaluation rules for this specific assessment</p>
                </div>
              </header>
              <div className="p-5 space-y-4">
                {/* Criteria Enable Toggle */}
                <div className="flex items-center justify-between p-3 rounded-xl bg-slate-50 border border-slate-200">
                  <div className="pr-3">
                    <label htmlFor="cr-criteria-enabled" className="text-xs font-semibold text-slate-800 cursor-pointer block">
                      Enable Code Review Criteria
                    </label>
                    <p className="text-[11px] text-slate-500 mt-0.5 leading-tight">
                      When enabled, code review status is &ldquo;Yes&rdquo; only if the student&apos;s score satisfies both minimum and maximum required scores.
                    </p>
                  </div>
                  <label className="relative inline-flex items-center cursor-pointer shrink-0">
                    <span className="sr-only">Enable Code Review Criteria</span>
                    <input
                      id="cr-criteria-enabled"
                      type="checkbox"
                      checked={form.codeReviewCriteriaEnabled}
                      onChange={(e) => setForm({ ...form, codeReviewCriteriaEnabled: e.target.checked })}
                      className="sr-only peer"
                    />
                    <div className="w-10 h-5 bg-slate-300 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-0.5 after:left-0.5 after:bg-white after:border-slate-300 after:border after:rounded-full after:h-4 after:w-4 after:transition-all peer-checked:bg-indigo-600"></div>
                  </label>
                </div>

                {form.codeReviewCriteriaEnabled && (
                  <div className="space-y-3.5 pt-1">
                    {/* Feature 1: Minimum Score Required */}
                    <Field
                      label="Minimum Score Required (%)"
                      htmlFor="cr-min-score"
                      hint={`Lowest score percentage the student must achieve (e.g. ${passPercentage}%)`}
                    >
                      <input
                        id="cr-min-score"
                        type="number"
                        min="0"
                        max="100"
                        placeholder={`e.g. ${passPercentage}`}
                        value={form.codeReviewMinPercentage}
                        onChange={(e) => setForm({ ...form, codeReviewMinPercentage: e.target.value })}
                        className={INPUT_CLASS}
                      />
                    </Field>

                    {/* Feature 2: Maximum Score Required */}
                    <Field
                      label="Maximum Score Required (%)"
                      htmlFor="cr-max-score"
                      hint="Highest score percentage allowed for code review eligibility (e.g. 100%)"
                    >
                      <input
                        id="cr-max-score"
                        type="number"
                        min="0"
                        max="100"
                        placeholder="e.g. 100"
                        value={form.codeReviewMaxPercentage}
                        onChange={(e) => setForm({ ...form, codeReviewMaxPercentage: e.target.value })}
                        className={INPUT_CLASS}
                      />
                    </Field>
                  </div>
                )}
              </div>
            </section>
          </div>
        </div>

        {/* Bottom action bar. Sticky so it stays reachable on a long page, with a
            translucent backdrop so content scrolling under it stays legible. The
            two buttons share one height/radius/font treatment and stack on narrow
            viewports (primary on top) so neither is stranded at a tap target. */}
        <div className="sticky bottom-0 z-20 -mx-4 mt-6 border-t border-gray-200 bg-white/95 px-4 py-3 backdrop-blur sm:-mx-6 sm:px-6">
          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:items-center sm:justify-end sm:gap-3">
            <Link
              to="/instructor/assessments"
              className="inline-flex items-center justify-center rounded-lg border border-gray-300 bg-white px-4 py-2.5 text-sm font-medium text-gray-700 transition-colors hover:bg-gray-50 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2"
            >
              Cancel
            </Link>
            <button
              type="submit"
              disabled={saveMutation.isPending}
              className="inline-flex items-center justify-center gap-2 rounded-lg bg-indigo-600 px-5 py-2.5 text-sm font-medium text-white transition-colors hover:bg-indigo-700 focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2 disabled:opacity-60"
            >
              <Save className="h-4 w-4" />
              {saveMutation.isPending ? 'Saving…' : 'Save Settings'}
            </button>
          </div>
        </div>
      </form>
    </div>
  );
}
