import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Settings, ShieldCheck, Layers, GitBranch, Monitor, Save, ArrowLeft,
  Loader2, Info,
} from 'lucide-react';
import { getAssessment, updateAssessmentSettings } from '../../features/assessment/assessmentService';
import { POPULAR_COMPILERS } from '../../features/coding/codeService';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import PageHeader from '../../components/common/PageHeader';
import toast from 'react-hot-toast';
import { cn } from '../../lib/utils';

/**
 * AssessmentConfigurationPage — the instructor's per-assessment configuration.
 *
 * The Admin assigns the Category + Subtype to the assessment (read-only here);
 * the instructor decides which compilers (types) students may use — either all
 * types or a specific subset. Saving writes the assessment's allowedCompilers.
 */
export default function AssessmentConfigurationPage() {
  const { assessmentId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { data: assessment, isLoading, error } = useQuery({
    queryKey: ['assessment', assessmentId],
    queryFn: () => getAssessment(assessmentId),
    enabled: !!assessmentId,
  });

  // Derive type from assessment-level or first section
  const effectiveType = assessment?.type || assessment?.sections?.[0]?.type;
  const typeName = (effectiveType?.name || '').toLowerCase();
  const isNonCodingType =
    /mcq|multiple\s*choice|objective|quiz|fill/i.test(typeName);

  // Compilers the Admin permitted for this type (blank = all permitted).
  const typePermittedCompilers = effectiveType?.allowedCompilers
    ? effectiveType.allowedCompilers
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean)
    : null;

  const availableCompilers = typePermittedCompilers
    ? POPULAR_COMPILERS.filter((c) => typePermittedCompilers.includes(c.id))
    : POPULAR_COMPILERS;

  const currentAllowed = assessment?.allowedCompilers || '';

  const [mode, setMode] = useState('all'); // 'all' | 'specific'
  const [selected, setSelected] = useState([]);

  useEffect(() => {
    if (!assessment) return;
    const allowed = (assessment.allowedCompilers || '')
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);
    if (allowed.length === 0) {
      setMode('all');
      setSelected([]);
    } else {
      setMode('specific');
      setSelected(allowed);
    }
  }, [assessment]);

  const saveMutation = useMutation({
    mutationFn: (allowedCompilers) =>
      updateAssessmentSettings(assessmentId, { allowedCompilers }),
    onSuccess: () => {
      toast.success('Assessment configuration saved');
      queryClient.invalidateQueries({ queryKey: ['assessment', assessmentId] });
      navigate('/instructor/assessments');
    },
    onError: (err) =>
      toast.error(err.response?.data?.message || 'Failed to save configuration'),
  });

  const toggleCompiler = (id) => {
    setSelected((prev) =>
      prev.includes(id) ? prev.filter((c) => c !== id) : [...prev, id],
    );
  };

  const handleSave = () => {
    if (isNonCodingType) {
      toast.error('This assessment type does not use compilers.');
      return;
    }
    if (mode === 'specific' && selected.length === 0) {
      toast.error('Select at least one compiler, or choose All types.');
      return;
    }
    saveMutation.mutate(mode === 'all' ? '' : selected.join(','));
  };

  if (isLoading) {
    return <LoadingSpinner message="Loading configuration..." className="h-64" />;
  }

  if (error || !assessment) {
    return (
      <div className="text-center py-12 text-gray-500">
        <p className="font-medium">Assessment not found</p>
        <button
          onClick={() => navigate('/instructor/assessments')}
          className="mt-3 text-sm text-indigo-600 hover:underline"
        >
          Back to assessments
        </button>
      </div>
    );
  }

  return (
    <div className="space-y-5 animate-fadeIn">
      <PageHeader
        variant="hero"
        eyebrow="Assessment Configuration"
        icon={Settings}
        title={assessment.title}
        subtitle="Configure how students experience this assessment."
      />

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5 items-start">
      {/* ─── Admin-assigned category & subtype (read-only) ─────────── */}
      <section className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5 h-full">
        <div className="flex items-center gap-2 mb-1">
          <ShieldCheck className="h-4 w-4 text-indigo-500" />
          <h2 className="text-sm font-bold text-gray-800">
            Assigned Category &amp; Subtype
          </h2>
        </div>
        <p className="text-xs text-gray-400 mb-4">
          Assigned by the Administrator for this assessment.
        </p>
        <div className="flex flex-wrap items-center gap-3">
          {(assessment.category || assessment.sections?.[0]?.category) ? (
            <span className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold bg-blue-50 text-blue-700 rounded-full border border-blue-100">
              <Layers className="h-3.5 w-3.5" /> {(assessment.category || assessment.sections?.[0]?.category)?.name}
            </span>
          ) : (
            <span className="text-sm text-gray-400">No category assigned — configure in sections</span>
          )}
          {(assessment.type || assessment.sections?.[0]?.type) ? (
            <span className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold bg-indigo-50 text-indigo-700 rounded-full border border-indigo-100">
              <GitBranch className="h-3.5 w-3.5" /> {(assessment.type || assessment.sections?.[0]?.type)?.name}
            </span>
          ) : (
            <span className="text-sm text-gray-400">No subtype assigned — configure in sections</span>
          )}
        </div>
      </section>

      <div className="lg:col-span-2">
      {/* ─── Compiler configuration ────────────────────────────────── */}
      {isNonCodingType ? (
        <section className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5 h-full">
          <div className="flex items-start gap-3">
            <Info className="h-5 w-5 text-sky-500 mt-0.5 shrink-0" />
            <div>
              <h2 className="text-sm font-bold text-gray-800">Compiler Configuration</h2>
              <p className="text-xs text-gray-500 mt-1 leading-relaxed">
                This assessment uses the <span className="font-semibold">{(assessment.type || assessment.sections?.[0]?.type)?.name}</span>{' '}
                format and does not require compiler selection. Students answer
                directly in the assessment interface.
              </p>
            </div>
          </div>
        </section>
      ) : (
        <section className="bg-white rounded-2xl border border-gray-200 shadow-sm p-5">
          <div className="flex items-center gap-2 mb-1">
            <Monitor className="h-4 w-4 text-indigo-500" />
            <h2 className="text-sm font-bold text-gray-800">
              Permitted Compilers (Types)
            </h2>
          </div>
          <p className="text-xs text-gray-400 mb-4">
            Choose which compilers students may use for this assessment — either all
            types or a specific subset.
          </p>

          {typePermittedCompilers && (
            <div className="mb-4 rounded-lg bg-amber-50 border border-amber-200 px-3 py-2 text-[11px] text-amber-700">
              The Admin restricts this subtype to:{' '}
              <span className="font-semibold">
                {typePermittedCompilers.map((id) => {
                  const c = POPULAR_COMPILERS.find((x) => x.id === id);
                  return c ? c.name : id;
                }).join(', ')}
              </span>
            </div>
          )}

          {availableCompilers.length === 0 ? (
            <p className="text-sm text-amber-600 bg-amber-50 border border-amber-200 rounded-lg px-3 py-2">
              The Admin has not permitted any supported compilers for this subtype.
            </p>
          ) : (
            <>
              {/* All types / specific types */}
              <div className="flex items-center gap-2 mb-4">
                <button
                  type="button"
                  onClick={() => setMode('all')}
                  className={cn(
                    'px-3.5 py-1.5 text-xs font-semibold rounded-lg border transition-colors',
                    mode === 'all'
                      ? 'bg-indigo-600 text-white border-indigo-600'
                      : 'bg-white text-gray-600 border-gray-300 hover:border-indigo-300',
                  )}
                >
                  All types
                </button>
                <button
                  type="button"
                  onClick={() => setMode('specific')}
                  className={cn(
                    'px-3.5 py-1.5 text-xs font-semibold rounded-lg border transition-colors',
                    mode === 'specific'
                      ? 'bg-indigo-600 text-white border-indigo-600'
                      : 'bg-white text-gray-600 border-gray-300 hover:border-indigo-300',
                  )}
                >
                  Specific types
                </button>
              </div>

              {mode === 'specific' && (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                  {availableCompilers.map((compiler) => {
                    const isSelected = selected.includes(compiler.id);
                    return (
                      <button
                        key={compiler.id}
                        type="button"
                        onClick={() => toggleCompiler(compiler.id)}
                        className={cn(
                          'flex items-center gap-3 px-3.5 py-2.5 rounded-xl border text-sm text-left transition-all',
                          isSelected
                            ? 'border-indigo-500 bg-indigo-50 text-indigo-900 font-medium shadow-sm shadow-indigo-500/10'
                            : 'border-gray-200 bg-white text-gray-700 hover:border-indigo-300 hover:bg-indigo-50/40',
                        )}
                      >
                        <span
                          className={cn(
                            'h-4 w-4 shrink-0 rounded border-2 flex items-center justify-center',
                            isSelected ? 'border-indigo-500 bg-indigo-500' : 'border-gray-300 bg-white',
                          )}
                        >
                          {isSelected && (
                            <svg className="h-2.5 w-2.5 text-white" viewBox="0 0 20 20" fill="currentColor">
                              <path fillRule="evenodd" d="M16.7 5.3a1 1 0 010 1.4l-8 8a1 1 0 01-1.4 0l-4-4a1 1 0 111.4-1.4L8 12.6l7.3-7.3a1 1 0 011.4 0z" clipRule="evenodd" />
                            </svg>
                          )}
                        </span>
                        {compiler.name}
                      </button>
                    );
                  })}
                </div>
              )}

              {mode === 'all' && (
                <p className="text-xs text-gray-500 bg-slate-50 border border-gray-200 rounded-lg px-3 py-2.5">
                  Students may use any of the supported compilers for this assessment.
                </p>
              )}
            </>
          )}

          <div className="flex items-center justify-end gap-3 mt-6 pt-4 border-t border-gray-100">
            <button
              onClick={() => navigate('/instructor/assessments')}
              className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-medium text-gray-600 hover:text-gray-900 hover:bg-gray-100 rounded-lg transition-colors"
            >
              <ArrowLeft className="h-4 w-4" /> Cancel
            </button>
            <button
              onClick={handleSave}
              disabled={saveMutation.isPending || availableCompilers.length === 0}
              className="inline-flex items-center gap-1.5 px-5 py-2 text-sm font-semibold bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg shadow-sm shadow-indigo-600/25 disabled:opacity-50 transition-colors"
            >
              {saveMutation.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <Save className="h-4 w-4" />
              )}
              Save Configuration
            </button>
          </div>
        </section>
      )}
      </div>
      </div>
    </div>
  );
}
