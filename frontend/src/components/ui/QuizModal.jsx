import { useState, useRef, useCallback } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  Loader2, CheckCircle, XCircle, HelpCircle, Save, Upload,
  FileText, Trash2, AlertCircle, Download, Eye, Code, Pencil,
  Globe, EyeOff
} from 'lucide-react';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import Modal from '../../components/ui/Modal';
import ConfirmDialog from '../common/ConfirmDialog';
import { cn } from '../../lib/utils';

const MAX_UPLOAD_SIZE_MB = 50;

function formatFileSize(bytes) {
  if (bytes < 1024) return bytes + ' B';
  if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
  return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
}

function downloadSampleCSV() {
  const csvContent = `Question,Code,Option 1,Option 2,Option 3,Option 4,Answer
"What is the primary purpose of the JVM?","","To compile Java source code into machine code","To provide a platform-independent execution environment","To manage database connections","To design user interfaces",B
"What is the output of this code?","public class Main {\n    public static void main(String[] args) {\n        System.out.println(10 + 20 + ""Hello"");\n    }\n}","1020Hello","30Hello","Hello1020","Hello30",B
"Which keyword is used to prevent a class from being inherited?","","static","final","abstract","private",B
"What does this code print?","int x = 5;\nSystem.out.println(x++ + ++x);","10","12","11","13",B
"Which is NOT a primitive data type in Java?","","int","String","boolean","double",B
`;

  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'quiz_questions_template.csv';
  link.click();
  URL.revokeObjectURL(url);
}

/** Code block component for displaying code snippets in questions */
function CodeBlock({ code }) {
  if (!code) return null;
  return (
    <div className="my-3 rounded-lg overflow-hidden border border-gray-700">
      <div className="flex items-center gap-2 px-4 py-2 bg-gray-800 border-b border-gray-700">
        <Code className="h-3.5 w-3.5 text-gray-400" />
        <span className="text-xs font-medium text-gray-400">Code</span>
      </div>
      <pre className="bg-gray-900 text-gray-100 p-4 overflow-x-auto text-sm leading-relaxed">
        <code className="font-mono whitespace-pre">{code}</code>
      </pre>
    </div>
  );
}

export default function QuizModal({ levelId, levelTitle, onClose, onChanged, levelPassPercent }) {
  const queryClient = useQueryClient();
  const baseUrl = `/instructor/levels/${levelId}/quiz`;
  const [isUploading, setIsUploading] = useState(false);
  const [isPreviewing, setIsPreviewing] = useState(false);
  const [isSaving, setIsSaving] = useState(false);
  const [saved, setSaved] = useState(false);
  const [title, setTitle] = useState('Overall Quiz');
  const [description, setDescription] = useState('Uploaded Quiz');
  const [questionsPerAttempt, setQuestionsPerAttempt] = useState('');
  const [durationMinutes, setDurationMinutes] = useState('');
  const [isPublished, setIsPublished] = useState(true);
  const [marksPerQuestion, setMarksPerQuestion] = useState('1');
  const [passingPercentage, setPassingPercentage] = useState('50');
  const [questions, setQuestions] = useState([]);
  const [selectedAnswers, setSelectedAnswers] = useState({});
  const [showResults, setShowResults] = useState(false);
  const [uploadedFile, setUploadedFile] = useState(null);
  const [errorMessage, setErrorMessage] = useState('');
  const [existingQuizzes, setExistingQuizzes] = useState([]);
  const [showExisting, setShowExisting] = useState(false);
  const [confirmDeleteQuizId, setConfirmDeleteQuizId] = useState(null);
  const [editingQuizId, setEditingQuizId] = useState(null);
  const [editTitle, setEditTitle] = useState('');
  const [editDescription, setEditDescription] = useState('');
  const [editQpa, setEditQpa] = useState('');
  const [editDuration, setEditDuration] = useState('');
  const [editPublished, setEditPublished] = useState(true);
  const [editMarks, setEditMarks] = useState('1');
  const [editPassPercent, setEditPassPercent] = useState('50');
  const [isEditing, setIsEditing] = useState(false);
  const fileInputRef = useRef(null);

  const invalidateQueries = useCallback(async () => {
    await Promise.allSettled([
      queryClient.invalidateQueries({ queryKey: ['instructor-level-quiz'] }),
      queryClient.invalidateQueries({ queryKey: ['student-quiz-start'] }),
      queryClient.invalidateQueries({ queryKey: ['course-player'] }),
      queryClient.invalidateQueries({ queryKey: ['course-module-attempts'] }),
      queryClient.invalidateQueries({ queryKey: ['quiz-attempts'] }),
      queryClient.invalidateQueries({ queryKey: ['quiz-pass-status'] }),
      queryClient.invalidateQueries({ queryKey: ['level-quiz'] }),
      queryClient.invalidateQueries({ queryKey: ['admin-level-quiz'] }),
      queryClient.invalidateQueries({ queryKey: ['course-levels'] }),
      queryClient.invalidateQueries({ queryKey: ['assessment-unlock'] }),
    ]);
  }, [queryClient]);

  const isOverSizeLimit = uploadedFile && (uploadedFile.size / (1024 * 1024)) > MAX_UPLOAD_SIZE_MB;

  const handleFileSelected = useCallback((e) => {
    const file = e.target.files?.[0];
    if (!file) return;

    const ext = file.name.split('.').pop()?.toLowerCase();
    if (ext !== 'csv') {
      setErrorMessage(`Unsupported file type: .${ext}. Only CSV files are supported.`);
      e.target.value = '';
      return;
    }

    if (file.size > MAX_UPLOAD_SIZE_MB * 1024 * 1024) {
      setErrorMessage(`File size (${formatFileSize(file.size)}) exceeds the ${MAX_UPLOAD_SIZE_MB} MB limit.`);
      e.target.value = '';
      return;
    }

    setUploadedFile(file);
    setErrorMessage('');
    setQuestions([]);
    setSaved(false);
    setShowResults(false);
    setSelectedAnswers({});
    e.target.value = '';
  }, []);

  const clearFile = () => {
    setUploadedFile(null);
    setErrorMessage('');
    setQuestions([]);
    setSaved(false);
  };

  const handlePreview = async () => {
    if (!uploadedFile) {
      setErrorMessage('Please select a file first.');
      return;
    }

    setIsPreviewing(true);
    setErrorMessage('');
    const toastId = toast.loading('Parsing quiz questions from file...');

    try {
      const formData = new FormData();
      formData.append('file', uploadedFile);

      const { data } = await api.post(`${baseUrl}/upload/preview`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
        timeout: 60000,
      });

      if (data.error) {
        setErrorMessage(data.error);
        toast.error(data.error || 'Failed to parse questions.', { id: toastId });
        return;
      }

      setQuestions(data.questions || []);
      toast.success(`Parsed ${data.questionsCount} questions! Review below.`, { id: toastId });
    } catch (error) {
      console.error('Preview error:', error);
      const msg = error.response?.data?.error || error.response?.data?.message || error.message || 'Failed to parse questions from file.';
      setErrorMessage(msg);
      toast.error(typeof msg === 'string' ? msg : 'Failed to parse questions.', { id: toastId });
    } finally {
      setIsPreviewing(false);
    }
  };

  const handleUploadAndSave = async () => {
    if (!uploadedFile) {
      setErrorMessage('Please select a file first.');
      return;
    }

    setIsUploading(true);
    setErrorMessage('');
    const toastId = toast.loading('Uploading and saving quiz questions...');

    try {
      const formData = new FormData();
      formData.append('file', uploadedFile);
      formData.append('title', title);
      formData.append('description', description);
      if (questionsPerAttempt) {
        formData.append('questionsPerAttempt', questionsPerAttempt);
      }
      if (durationMinutes) {
        formData.append('durationMinutes', durationMinutes);
      }
      formData.append('published', isPublished);
      if (marksPerQuestion) {
        formData.append('marksPerQuestion', marksPerQuestion);
      }
      if (passingPercentage) {
        formData.append('passingPercentage', passingPercentage);
      }

      const { data } = await api.post(`${baseUrl}/upload`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
        timeout: 60000,
      });

      if (data.error) {
        setErrorMessage(data.error);
        toast.error(data.error || 'Upload failed.', { id: toastId });
        return;
      }

      setSaved(true);
      setQuestions(data.quiz?.questions || []);
      toast.success(data.message || 'Quiz uploaded successfully!', { id: toastId });
      await invalidateQueries();
      onChanged?.();
    } catch (error) {
      console.error('Upload error:', error);
      const msg = error.response?.data?.error || error.response?.data?.message || error.message || 'Failed to upload quiz.';
      setErrorMessage(msg);
      toast.error(typeof msg === 'string' ? msg : 'Upload failed.', { id: toastId });
    } finally {
      setIsUploading(false);
    }
  };

  const handleSavePreviewedQuiz = async () => {
    if (questions.length === 0) return;
    setIsSaving(true);
    try {
      await api.post(baseUrl, {
        title,
        description,
        questionsPerAttempt: questionsPerAttempt ? Number(questionsPerAttempt) : null,
        durationMinutes: durationMinutes ? Number(durationMinutes) : null,
        published: isPublished,
        marksPerQuestion: marksPerQuestion ? Number(marksPerQuestion) : 1,
        passingPercentage: passingPercentage ? Number(passingPercentage) : 50,
        questions: questions.map((q) => ({
          questionText: q.questionText,
          code: q.code || null,
          optionA: q.optionA,
          optionB: q.optionB,
          optionC: q.optionC,
          optionD: q.optionD,
          correctOption: q.correctOption,
          marks: q.marks ? Number(q.marks) : 1,
        })),
      });
      setSaved(true);
      toast.success('Quiz saved successfully! It is now available for students.');
      await invalidateQueries();
      onChanged?.();
    } catch (error) {
      console.error('Save quiz error:', error);
      toast.error('Failed to save quiz.');
    } finally {
      setIsSaving(false);
    }
  };

  const handleSelectAnswer = (questionIndex, option) => {
    if (showResults) return;
    setSelectedAnswers((prev) => ({ ...prev, [questionIndex]: option }));
  };

  const handleSubmitPreview = () => {
    if (Object.keys(selectedAnswers).length < questions.length) {
      toast.error('Please answer all questions before submitting.');
      return;
    }
    setShowResults(true);
    const correct = questions.filter((q, i) => selectedAnswers[i] === q.correctOption).length;
    toast.success(`Preview Score: ${correct} / ${questions.length}`);
  };

  const handleReset = () => {
    setQuestions([]);
    setUploadedFile(null);
    setSaved(false);
    setShowResults(false);
    setSelectedAnswers({});
    setQuestionsPerAttempt('');
    setErrorMessage('');
  };

  const loadExistingQuizzes = async () => {
    try {
      const { data } = await api.get(baseUrl);
      setExistingQuizzes(data || []);
      setShowExisting(true);
    } catch {
      toast.error('Failed to load existing quizzes.');
    }
  };

  const deleteQuiz = async (quizId) => {
    try {
      await api.delete(`${baseUrl}/${quizId}`);
      toast.success('Quiz deleted.');
      setExistingQuizzes((prev) => prev.filter((q) => q.quizId !== quizId));
      await invalidateQueries();
      onChanged?.();
    } catch {
      toast.error('Failed to delete quiz.');
    }
  };

  const togglePublishQuiz = async (quiz) => {
    try {
      const newStatus = !(quiz.published !== false);
      await api.patch(`${baseUrl}/${quiz.quizId}/publish`, null, {
        params: { published: newStatus },
      });
      setExistingQuizzes((prev) =>
        prev.map((q) => (q.quizId === quiz.quizId ? { ...q, published: newStatus } : q))
      );
      toast.success(newStatus ? 'Quiz published! Visible to students.' : 'Quiz unpublished (draft).');
      await invalidateQueries();
      onChanged?.();
    } catch (err) {
      console.error('Toggle publish error:', err);
      toast.error('Failed to change publish status.');
    }
  };

  const startEditingQuiz = (quiz) => {
    setEditingQuizId(quiz.quizId);
    setEditTitle(quiz.title || '');
    setEditDescription(quiz.description || '');
    setEditQpa(quiz.questionsPerAttempt ? String(quiz.questionsPerAttempt) : '');
    setEditDuration(quiz.durationMinutes ? String(quiz.durationMinutes) : '');
    setEditPublished(quiz.published !== false);
    setEditMarks(quiz.marksPerQuestion ? String(quiz.marksPerQuestion) : '1');
    setEditPassPercent(
      levelPassPercent != null ? String(levelPassPercent)
        : quiz.passingPercentage ? String(quiz.passingPercentage) : '50'
    );
    setIsEditing(false);
  };

  const cancelEditingQuiz = () => {
    setEditingQuizId(null);
  };

  const saveQuizEdit = async () => {
    if (!editingQuizId) return;
    setIsEditing(true);
    try {
      const { data } = await api.put(`${baseUrl}/${editingQuizId}`, {
        title: editTitle,
        description: editDescription,
        questionsPerAttempt: editQpa ? Number(editQpa) : null,
        durationMinutes: editDuration ? Number(editDuration) : null,
        published: editPublished,
        marksPerQuestion: editMarks ? Number(editMarks) : 1,
        passingPercentage: editPassPercent ? Number(editPassPercent) : 50,
      });
      setExistingQuizzes((prev) =>
        prev.map((q) => (q.quizId === editingQuizId ? { ...q, ...data } : q))
      );
      toast.success('Quiz settings updated.');
      setEditingQuizId(null);
      await invalidateQueries();
      onChanged?.();
    } catch (err) {
      console.error('Update quiz error:', err);
      toast.error(err.response?.data?.message || 'Failed to update quiz.');
    } finally {
      setIsEditing(false);
    }
  };

  const getOptionStyle = (questionIndex, optionKey) => {
    const base = 'w-full text-left px-4 py-3 rounded-lg border-2 transition-all text-sm font-medium';
    if (!showResults) {
      return selectedAnswers[questionIndex] === optionKey
        ? `${base} border-indigo-500 bg-indigo-50 text-indigo-700`
        : `${base} border-gray-200 hover:border-gray-300 hover:bg-gray-50 text-gray-700`;
    }
    const isCorrect = questions[questionIndex].correctOption === optionKey;
    const isSelected = selectedAnswers[questionIndex] === optionKey;
    if (isCorrect) return `${base} border-green-500 bg-green-50 text-green-700`;
    if (isSelected && !isCorrect) return `${base} border-red-400 bg-red-50 text-red-600`;
    return `${base} border-gray-200 text-gray-400`;
  };

  const score = showResults
    ? questions.filter((q, i) => selectedAnswers[i] === q.correctOption).length
    : null;

  const totalExistingQuestions = existingQuizzes.reduce(
    (sum, q) => sum + (q.questions?.length || 0), 0
  );

  return (
    <Modal isOpen onClose={onClose} title={`Quiz — ${levelTitle}`} size="2xl">
      <div className="space-y-6">

        {/* UPLOAD SECTION (shown when no questions parsed yet) */}
        {!isPreviewing && !isUploading && questions.length === 0 && (
          <div className="space-y-5">

            {/* Quiz Title & Description */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Quiz Title</label>
                <input
                  type="text"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  className="w-full px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Description</label>
                <input
                  type="text"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  className="w-full px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                />
              </div>
            </div>

            {/* Questions Per Attempt (QPA) */}
            <div className="bg-indigo-50 border border-indigo-100 rounded-lg p-4">
              <label className="block text-sm font-medium text-gray-800 mb-1">
                Questions Per Attempt
                <span className="text-gray-400 font-normal ml-1">(optional)</span>
              </label>
              <input
                type="number"
                min="1"
                value={questionsPerAttempt}
                onChange={(e) => setQuestionsPerAttempt(e.target.value)}
                placeholder="All questions"
                className="w-full sm:w-56 px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
              />
              <p className="text-xs text-indigo-600/70 mt-1.5">
                Leave blank to present all questions. If set, each student attempt draws a random
                subset of this size from the question pool, and that subset is frozen and persisted
                for the attempt (survives refresh / navigation).
              </p>
            </div>

            {/* Time Limit */}
            <div className="bg-indigo-50 border border-indigo-100 rounded-lg p-4">
              <label className="block text-sm font-medium text-gray-800 mb-1">
                Time Limit (minutes)
                <span className="text-gray-400 font-normal ml-1">(optional)</span>
              </label>
              <input
                type="number"
                min="1"
                value={durationMinutes}
                onChange={(e) => setDurationMinutes(e.target.value)}
                placeholder="No limit"
                className="w-full sm:w-56 px-3 py-2.5 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
              />
              <p className="text-xs text-indigo-600/70 mt-1.5">
                Leave blank for no time limit. If set, the quiz auto-submits when the timer reaches
                zero; the countdown is fixed when the student first opens the quiz.
              </p>
            </div>

            {/* Marks & Passing Criteria & Publish */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="bg-indigo-50/70 border border-indigo-100 rounded-lg p-3.5">
                <label className="block text-xs font-semibold text-gray-800 mb-1">
                  Marks per Question
                </label>
                <input
                  type="number"
                  min="1"
                  value={marksPerQuestion}
                  onChange={(e) => setMarksPerQuestion(e.target.value)}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                />
                <span className="text-[11px] text-gray-500 block mt-1">
                  Default 1 mark per question.
                </span>
              </div>
              <div className="bg-indigo-50/70 border border-indigo-100 rounded-lg p-3.5">
                <label className="block text-xs font-semibold text-gray-800 mb-1">
                  Pass Percentage (%)
                </label>
                <input
                  type="number"
                  min="1"
                  max="100"
                  value={passingPercentage}
                  onChange={(e) => setPassingPercentage(e.target.value)}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm bg-white focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                />
                <span className="text-[11px] text-gray-500 block mt-1">
                  Score % required to pass (e.g. 50%).
                </span>
              </div>
            </div>

            <div className="flex items-center gap-2 p-3 bg-slate-50 border border-gray-200 rounded-lg">
              <input
                type="checkbox"
                id="publishImmediately"
                checked={isPublished}
                onChange={(e) => setIsPublished(e.target.checked)}
                className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
              />
              <label htmlFor="publishImmediately" className="text-xs font-semibold text-gray-800 cursor-pointer">
                Publish quiz immediately (students can view and take this quiz)
              </label>
            </div>

            {/* File Upload Area */}
            <div className="space-y-3">
              <label className="block text-sm font-semibold text-gray-700">
                <Upload className="inline h-4 w-4 mr-1" />
                Upload Quiz Questions (CSV)
                <span className="text-gray-400 font-normal ml-1">(max {MAX_UPLOAD_SIZE_MB} MB)</span>
              </label>

              <input
                ref={fileInputRef}
                type="file"
                accept=".csv"
                onChange={handleFileSelected}
                className="hidden"
              />

              <div
                className="border-2 border-dashed border-gray-300 rounded-lg p-8 text-center hover:border-indigo-400 transition-colors cursor-pointer"
                onClick={() => fileInputRef.current?.click()}
              >
                <Upload className="h-10 w-10 text-gray-300 mx-auto mb-3" />
                <p className="text-sm text-gray-600 font-medium">
                  Click to select a CSV file
                </p>
                <p className="text-xs text-gray-400 mt-1.5">
                  Required columns: Question, Code, Option 1, Option 2, Option 3, Option 4, Answer
                </p>
              </div>

              {uploadedFile && (
                <div className="flex items-center justify-between px-4 py-3 bg-indigo-50 rounded-lg border border-indigo-200">
                  <span className="text-sm text-indigo-700 font-medium truncate flex-1 mr-3">
                    <FileText className="inline h-4 w-4 mr-1.5 text-indigo-500" />
                    {uploadedFile.name}
                    <span className="text-indigo-400 ml-1.5">({formatFileSize(uploadedFile.size)})</span>
                  </span>
                  <button
                    type="button"
                    onClick={clearFile}
                    className="text-indigo-400 hover:text-red-500 shrink-0"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              )}
            </div>

            {/* Format Guide */}
            <div className="bg-amber-50 border border-amber-200 rounded-lg p-4">
              <h4 className="text-sm font-semibold text-amber-800 mb-2">CSV Format Guide</h4>
              <div className="text-xs text-amber-700 space-y-1">
                <p>Your CSV file must have these column headers:</p>
                <div className="bg-amber-100 rounded p-2 mt-1 overflow-x-auto">
                  <table className="text-xs w-full">
                    <thead>
                      <tr className="border-b border-amber-300">
                        <th className="text-left py-1 px-2 font-bold">Question</th>
                        <th className="text-left py-1 px-2 font-bold">Code</th>
                        <th className="text-left py-1 px-2 font-bold">Option 1</th>
                        <th className="text-left py-1 px-2 font-bold">Option 2</th>
                        <th className="text-left py-1 px-2 font-bold">Option 3</th>
                        <th className="text-left py-1 px-2 font-bold">Option 4</th>
                        <th className="text-left py-1 px-2 font-bold">Answer</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr>
                        <td className="py-1 px-2">What is JVM?</td>
                        <td className="py-1 px-2 text-amber-500 italic">(optional)</td>
                        <td className="py-1 px-2">Compiler</td>
                        <td className="py-1 px-2">Runtime env</td>
                        <td className="py-1 px-2">Database</td>
                        <td className="py-1 px-2">Editor</td>
                        <td className="py-1 px-2">B</td>
                      </tr>
                    </tbody>
                  </table>
                </div>
                <p className="mt-2">
                  <strong>Answer</strong> accepts: <code>A-D</code>, <code>1-4</code>, or <code>Option 1-4</code>.{' '}
                  <strong>Code</strong> column is optional — leave empty if no code snippet.
                </p>
              </div>
              <button
                type="button"
                onClick={downloadSampleCSV}
                className="mt-3 inline-flex items-center text-xs font-medium text-amber-700 hover:text-amber-900"
              >
                <Download className="h-3.5 w-3.5 mr-1" />
                Download sample CSV template
              </button>
            </div>

            {/* Action Buttons */}
            <div className="flex gap-3">
              <button
                type="button"
                onClick={handlePreview}
                disabled={!uploadedFile || isPreviewing}
                className="flex-1 inline-flex justify-center items-center px-4 py-3 bg-white border-2 border-indigo-500 text-indigo-600 rounded-xl hover:bg-indigo-50 font-medium text-sm disabled:opacity-50 transition-all"
              >
                <Eye className="h-4 w-4 mr-2" />
                Preview Questions
              </button>
              <button
                type="button"
                onClick={handleUploadAndSave}
                disabled={!uploadedFile || isUploading || isOverSizeLimit}
                className="flex-1 inline-flex justify-center items-center px-4 py-3 bg-gradient-to-r from-green-600 to-emerald-600 text-white rounded-xl hover:from-green-700 hover:to-emerald-700 font-medium text-sm disabled:opacity-50 shadow-sm transition-all"
              >
                <Upload className="h-4 w-4 mr-2" />
                Upload & Save
              </button>
            </div>

            {/* View Existing Quizzes */}
            <div className="pt-2 border-t border-gray-100">
              <button
                type="button"
                onClick={loadExistingQuizzes}
                className="text-sm text-gray-500 hover:text-indigo-600 font-medium"
              >
                View existing uploaded quizzes for this level →
              </button>

              {showExisting && (
                <div className="mt-3 space-y-2">
                  {existingQuizzes.length === 0 ? (
                    <p className="text-sm text-gray-400 italic">No quizzes uploaded yet.</p>
                  ) : (
                    <>
                      <p className="text-xs text-gray-500">
                        {existingQuizzes.length} quiz(zes) · {totalExistingQuestions} total questions in pool
                      </p>
                      {existingQuizzes.map((q) => {
                        const isPub = q.published !== false;
                        return (
                          <div key={q.quizId} className="px-3.5 py-3 bg-gray-50 rounded-lg space-y-2 border border-gray-100">
                            <div className="flex items-center justify-between gap-2">
                              <div className="min-w-0 flex-1">
                                <div className="flex items-center gap-2 flex-wrap">
                                  <span className="text-sm font-semibold text-gray-800">{q.title}</span>
                                  <span className="text-xs text-gray-400">
                                    ({q.questions?.length || 0} questions)
                                  </span>
                                  <span
                                    className={cn(
                                      'inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border',
                                      isPub
                                        ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                                        : 'bg-amber-50 text-amber-700 border-amber-200'
                                    )}
                                  >
                                    {isPub ? (
                                      <><Globe className="h-3 w-3" /> Published</>
                                    ) : (
                                      <><EyeOff className="h-3 w-3" /> Draft (Hidden)</>
                                    )}
                                  </span>
                                </div>
                                <div className="flex items-center gap-2 mt-1.5 flex-wrap">
                                  {q.questionsPerAttempt ? (
                                    <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-semibold bg-violet-50 text-violet-700 border border-violet-100">
                                      {q.questionsPerAttempt} per attempt
                                    </span>
                                  ) : (
                                    <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-semibold bg-gray-100 text-gray-500 border border-gray-200">
                                      All per attempt
                                    </span>
                                  )}
                                  {q.durationMinutes && (
                                    <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-semibold bg-blue-50 text-blue-700 border border-blue-100">
                                      {q.durationMinutes} min
                                    </span>
                                  )}
                                  <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-medium bg-slate-100 text-slate-600 border border-slate-200">
                                    {q.marksPerQuestion || 1} mark/q
                                  </span>
                                  <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-medium bg-indigo-50 text-indigo-700 border border-indigo-100">
                                    {q.passingPercentage || 50}% to pass
                                  </span>
                                </div>
                              </div>
                              <div className="flex items-center gap-1.5 shrink-0">
                                <button
                                  type="button"
                                  onClick={() => togglePublishQuiz(q)}
                                  className={cn(
                                    'px-2.5 py-1 text-xs font-semibold rounded-lg border transition-colors',
                                    isPub
                                      ? 'text-amber-700 bg-amber-50 hover:bg-amber-100 border-amber-200'
                                      : 'text-emerald-700 bg-emerald-50 hover:bg-emerald-100 border-emerald-200'
                                  )}
                                  title={isPub ? 'Unpublish quiz (hide from students)' : 'Publish quiz (visible to students)'}
                                >
                                  {isPub ? 'Unpublish' : 'Publish'}
                                </button>
                                <button
                                  onClick={() => startEditingQuiz(q)}
                                  className="p-1.5 rounded-lg text-gray-400 hover:text-indigo-600 hover:bg-indigo-50"
                                  title="Edit quiz settings"
                                >
                                  <Pencil className="h-4 w-4" />
                                </button>
                                <button
                                  onClick={() => setConfirmDeleteQuizId(q.quizId)}
                                  className="p-1.5 rounded-lg text-gray-400 hover:text-red-500 hover:bg-red-50"
                                  title="Delete quiz"
                                >
                                  <Trash2 className="h-4 w-4" />
                                </button>
                              </div>
                            </div>

                            {/* Inline edit form */}
                            {editingQuizId === q.quizId && (
                              <div className="mt-2 pt-3 border-t border-gray-200 space-y-3 bg-white p-3 rounded-lg">
                                <div>
                                  <label className="block text-xs font-medium text-gray-600 mb-1">Title</label>
                                  <input
                                    type="text"
                                    value={editTitle}
                                    onChange={(e) => setEditTitle(e.target.value)}
                                    className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                                  />
                                </div>
                                <div>
                                  <label className="block text-xs font-medium text-gray-600 mb-1">Description</label>
                                  <input
                                    type="text"
                                    value={editDescription}
                                    onChange={(e) => setEditDescription(e.target.value)}
                                    className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                                  />
                                </div>
                                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                                  <div>
                                    <label className="block text-xs font-medium text-gray-600 mb-1">
                                      Questions Per Attempt{' '}
                                      <span className="text-gray-400 font-normal">(blank = all)</span>
                                    </label>
                                    <input
                                      type="number"
                                      min="1"
                                      value={editQpa}
                                      onChange={(e) => setEditQpa(e.target.value)}
                                      placeholder="All questions"
                                      className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                                    />
                                  </div>
                                  <div>
                                    <label className="block text-xs font-medium text-gray-600 mb-1">
                                      Time Limit (minutes){' '}
                                      <span className="text-gray-400 font-normal">(blank = none)</span>
                                    </label>
                                    <input
                                      type="number"
                                      min="1"
                                      value={editDuration}
                                      onChange={(e) => setEditDuration(e.target.value)}
                                      placeholder="No limit"
                                      className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                                    />
                                  </div>
                                </div>
                                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                                  <div>
                                    <label className="block text-xs font-medium text-gray-600 mb-1">Marks per Question</label>
                                    <input
                                      type="number"
                                      min="1"
                                      value={editMarks}
                                      onChange={(e) => setEditMarks(e.target.value)}
                                      className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                                    />
                                  </div>
                                  <div>
                                    <label className="block text-xs font-medium text-gray-600 mb-1">Passing Percentage (%)</label>
                                    <input
                                      type="number"
                                      min="1"
                                      max="100"
                                      value={editPassPercent}
                                      onChange={(e) => setEditPassPercent(e.target.value)}
                                      className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:ring-2 focus:ring-indigo-500 focus:border-indigo-500"
                                    />
                                  </div>
                                </div>
                                <div className="flex items-center gap-2 pt-1">
                                  <input
                                    type="checkbox"
                                    id={`editPublished-${q.quizId}`}
                                    checked={editPublished}
                                    onChange={(e) => setEditPublished(e.target.checked)}
                                    className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
                                  />
                                  <label htmlFor={`editPublished-${q.quizId}`} className="text-xs font-medium text-gray-700 cursor-pointer">
                                    Published (visible to enrolled students in Student Portal)
                                  </label>
                                </div>
                                <div className="flex justify-end gap-2 pt-2">
                                  <button
                                    type="button"
                                    onClick={cancelEditingQuiz}
                                    className="px-3 py-1.5 text-xs font-medium text-gray-600 bg-gray-100 hover:bg-gray-200 rounded-lg"
                                  >
                                    Cancel
                                  </button>
                                  <button
                                    type="button"
                                    onClick={saveQuizEdit}
                                    disabled={isEditing}
                                    className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold text-white bg-indigo-600 hover:bg-indigo-700 rounded-lg disabled:opacity-50"
                                  >
                                    {isEditing ? (
                                      <><Loader2 className="h-3.5 w-3.5 animate-spin" /> Saving...</>
                                    ) : (
                                      <><Save className="h-3.5 w-3.5" /> Save Settings</>
                                    )}
                                  </button>
                                </div>
                              </div>
                            )}
                          </div>
                        );
                      })}
                    </>
                  )}
                </div>
              )}
            </div>
          </div>
        )}

        {/* ERROR MESSAGE */}
        {errorMessage && (
          <div className="bg-red-50 border border-red-200 rounded-lg p-4 flex items-start gap-3">
            <AlertCircle className="h-5 w-5 text-red-500 mt-0.5 shrink-0" />
            <p className="text-sm font-medium text-red-800">{errorMessage}</p>
          </div>
        )}

        {/* LOADING STATE */}
        {(isPreviewing || isUploading) && (
          <div className="flex flex-col items-center justify-center py-12 text-gray-500">
            <Loader2 className="animate-spin h-10 w-10 text-indigo-500 mb-4" />
            <p className="text-sm font-medium">
              {isPreviewing ? 'Parsing questions from file...' : 'Uploading and saving quiz...'}
            </p>
            <p className="text-xs text-gray-400 mt-1">This may take a few seconds.</p>
          </div>
        )}

        {/* SCORE BANNER */}
        {showResults && (
          <div className={`p-4 rounded-lg text-center font-semibold text-lg ${
            score === questions.length
              ? 'bg-green-50 text-green-700 border border-green-200'
              : score >= questions.length / 2
              ? 'bg-yellow-50 text-yellow-700 border border-yellow-200'
              : 'bg-red-50 text-red-700 border border-red-200'
          }`}>
            Preview Score: {score} / {questions.length}
            {score === questions.length && ' — Perfect! 🎉'}
          </div>
        )}

        {/* QUESTIONS */}
        {!isPreviewing && !isUploading && questions.length > 0 && (
          <div className="space-y-6 max-h-[55dvh] overflow-y-auto pr-1">
            <div className="flex items-center justify-between bg-indigo-50 rounded-lg px-4 py-2">
              <span className="text-sm font-medium text-indigo-700">
                {questions.length} question{questions.length !== 1 ? 's' : ''} parsed
              </span>
              {saved && (
                <span className="inline-flex items-center text-sm text-green-600 font-medium">
                  <CheckCircle className="h-4 w-4 mr-1" /> Saved to database
                </span>
              )}
            </div>

            {questions.map((q, idx) => (
              <div key={idx} className="bg-white border border-gray-200 rounded-xl p-5 space-y-3">
                <div className="flex items-start gap-3">
                  <span className="inline-flex items-center justify-center w-7 h-7 rounded-full bg-indigo-100 text-indigo-700 text-sm font-bold shrink-0">
                    {idx + 1}
                  </span>
                  <p className="text-gray-800 font-medium leading-relaxed">{q.questionText}</p>
                </div>

                {q.code && <div className="pl-10"><CodeBlock code={q.code} /></div>}

                <div className="grid gap-2 pl-10">
                  {['A', 'B', 'C', 'D'].map((optKey) => {
                    const optionValue = q[`option${optKey}`];
                    if (!optionValue) return null;
                    return (
                      <button
                        key={optKey}
                        onClick={() => handleSelectAnswer(idx, optKey)}
                        className={getOptionStyle(idx, optKey)}
                        disabled={showResults}
                      >
                        <span className="font-bold mr-2">{optKey}.</span>
                        {optionValue}
                        {showResults && q.correctOption === optKey && (
                          <CheckCircle className="inline h-4 w-4 ml-2 text-green-600" />
                        )}
                        {showResults && selectedAnswers[idx] === optKey && q.correctOption !== optKey && (
                          <XCircle className="inline h-4 w-4 ml-2 text-red-500" />
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>
        )}

        {/* ACTIONS */}
        {!isPreviewing && !isUploading && questions.length > 0 && (
          <div className="flex justify-end gap-3 pt-4 border-t border-gray-200">
            <button
              type="button"
              onClick={handleReset}
              className="px-4 py-2.5 bg-gray-100 text-gray-700 rounded-lg hover:bg-gray-200 font-medium text-sm"
            >
              ← Upload Another
            </button>
            {!saved && (
              <button
                onClick={handleSavePreviewedQuiz}
                disabled={isSaving}
                className="inline-flex items-center px-5 py-2.5 bg-green-600 text-white rounded-lg hover:bg-green-700 font-medium text-sm disabled:opacity-50"
              >
                {isSaving ? (
                  <><Loader2 className="animate-spin h-4 w-4 mr-2" />Saving...</>
                ) : (
                  <><Save className="h-4 w-4 mr-2" />Save Quiz</>
                )}
              </button>
            )}
            {saved && (
              <span className="inline-flex items-center px-5 py-2.5 bg-green-50 text-green-700 border border-green-200 rounded-lg font-medium text-sm">
                <CheckCircle className="h-4 w-4 mr-2" /> Saved
              </span>
            )}
            {!showResults ? (
              <button
                onClick={handleSubmitPreview}
                className="px-6 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 font-medium text-sm"
              >
                Preview Quiz
              </button>
            ) : (
              <button
                onClick={() => { setShowResults(false); setSelectedAnswers({}); }}
                className="px-6 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 font-medium text-sm"
              >
                Retry Preview
              </button>
            )}
          </div>
        )}

        <ConfirmDialog
          isOpen={!!confirmDeleteQuizId}
          onClose={() => setConfirmDeleteQuizId(null)}
          onConfirm={async () => {
            const id = confirmDeleteQuizId;
            setConfirmDeleteQuizId(null);
            await deleteQuiz(id);
          }}
          title="Delete Quiz"
          message="Are you sure you want to delete this quiz and all its questions? This cannot be undone."
          confirmLabel="Delete"
          variant="danger"
        />
      </div>
    </Modal>
  );
}
