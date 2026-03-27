<<<<<<< Updated upstream
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Calendar, Clock, MapPin, Users, Trash2,
  ChevronRight, Search, Code2, Eye, BookOpen, Settings, FileText, Upload
} from 'lucide-react';
import {
  getMyAssessments, deleteAssessment, ensureAssessmentForCourse,
  ASSESSMENT_STATUS,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

export default function ManageAssessmentsPage() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [search, setSearch] = useState('');

  // Fetch instructor's courses — the primary entities
  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const res = await api.get('/courses/mine');
      return res.data;
    },
  });

  // Fetch existing assessments to overlay status on course cards
  const { data: assessments = [], isLoading: loadingAssessments } = useQuery({
    queryKey: ['instructor-assessments'],
    queryFn: getMyAssessments,
  });

  const deleteMutation = useMutation({
    mutationFn: (id) => deleteAssessment(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      toast.success('Assessment deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  // Create a lookup: courseId → assessment
  const assessmentByCourse = {};
  assessments.forEach((a) => {
    if (a.course?.courseId) {
      assessmentByCourse[a.course.courseId] = a;
    }
  });

  const filtered = courses.filter((c) =>
    c.title.toLowerCase().includes(search.toLowerCase())
  );

  const statusColors = {
    DRAFT: 'bg-gray-100 text-gray-600',
    SCHEDULED: 'bg-blue-100 text-blue-700',
    IN_PROGRESS: 'bg-yellow-100 text-yellow-700',
    COMPLETED: 'bg-green-100 text-green-700',
    CANCELLED: 'bg-red-100 text-red-600',
  };

  // Navigate to assessment sub-page, auto-creating assessment if needed
  const handleAction = async (courseId, path) => {
    let assessment = assessmentByCourse[courseId];
    if (!assessment) {
      try {
        assessment = await ensureAssessmentForCourse(courseId);
        queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      } catch (err) {
        toast.error(err.response?.data?.message || 'Failed to set up assessment');
        return;
      }
    }
    navigate(`/instructor/assessments/${assessment.assessmentId}/${path}`);
  };

  if (loadingCourses || loadingAssessments) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold text-gray-900">Assessments</h1>
          <p className="text-gray-500 mt-1">
            Manage coding assessments for your courses.
          </p>
        </div>
      </div>

      {/* Search */}
      <div className="relative max-w-md">
        <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="w-full pl-9 pr-3 py-2 text-sm border border-gray-300 rounded-lg focus:ring-2 focus:ring-blue-500 focus:border-transparent"
          placeholder="Search courses..."
        />
      </div>

      {/* Course List */}
      {filtered.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
          <BookOpen className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500 font-medium">No courses found</p>
          <p className="text-gray-400 text-sm mt-1">
            Create a course first in{' '}
            <Link to="/instructor/courses" className="text-blue-600 hover:underline">
              My Courses
            </Link>{' '}
            to set up assessments.
          </p>
        </div>
      ) : (
        <div className="space-y-3">
          {filtered.map((course) => {
            const assessment = assessmentByCourse[course.courseId];
            const questionCount = assessment?.questions?.length || 0;

            return (
              <div
                key={course.courseId}
                className="bg-white rounded-xl border border-gray-200 shadow-sm hover:shadow-md transition-shadow"
              >
                <div className="p-5 space-y-3">
                  {/* Course title & assessment status */}
                  <div className="flex items-start justify-between">
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center gap-3">
                        <BookOpen className="h-5 w-5 text-blue-500 shrink-0" />
                        <h3 className="font-semibold text-gray-900 truncate">{course.title}</h3>
                        {assessment ? (
                          <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${statusColors[assessment.status] || 'bg-gray-100 text-gray-600'}`}>
                            {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
                          </span>
                        ) : (
                          <span className="px-2 py-0.5 text-xs font-semibold rounded-full bg-gray-50 text-gray-400 border border-gray-200">
                            No Assessment
                          </span>
                        )}
                      </div>
                      {course.category && (
                        <p className="text-xs text-gray-400 mt-1 ml-8">{course.category}</p>
                      )}
                    </div>
                  </div>

                  {/* Assessment details (if exists) */}
                  {assessment && (
                    <div className="flex flex-wrap items-center gap-4 text-xs text-gray-400 ml-8">
                      <span className="inline-flex items-center gap-1">
                        <Code2 className="h-3.5 w-3.5" />
                        {questionCount} question{questionCount !== 1 ? 's' : ''}
                      </span>
                      {assessment.scheduledAt && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1">
                          <Calendar className="h-3.5 w-3.5" />
                          {new Date(assessment.scheduledAt).toLocaleString()}
                        </span>
                      )}
                      {assessment.durationMinutes && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1">
                          <Clock className="h-3.5 w-3.5" /> {assessment.durationMinutes} mins
                        </span>
                      )}
                      {assessment.venue && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3.5 w-3.5" /> {assessment.venue}
                        </span>
                      )}
                      <span className="inline-flex items-center gap-1">
                        <Users className="h-3.5 w-3.5" />
                        {assessment.bookedSlots || 0}/{assessment.totalSlots} slots
                      </span>
                    </div>
                  )}

                  {/* Actions */}
                  <div className="flex items-center gap-2 ml-8 pt-1">
                    <button
                      onClick={() => handleAction(course.courseId, 'questions')}
                      className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-green-700 bg-green-50 rounded-lg hover:bg-green-100 transition-colors"
                    >
                      <Upload className="h-3.5 w-3.5" /> Questions
                    </button>
                    <button
                      onClick={() => handleAction(course.courseId, 'settings')}
                      className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-gray-600 bg-gray-100 rounded-lg hover:bg-gray-200 transition-colors"
                    >
                      <Settings className="h-3.5 w-3.5" /> Settings
                    </button>
                    <button
                      onClick={() => handleAction(course.courseId, 'students')}
                      className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-blue-600 bg-blue-50 rounded-lg hover:bg-blue-100 transition-colors"
                    >
                      <Eye className="h-3.5 w-3.5" /> Students
                    </button>
                    {assessment && (
                      <>
                        <button
                          onClick={() => handleAction(course.courseId, 'results')}
                          className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-purple-600 bg-purple-50 rounded-lg hover:bg-purple-100 transition-colors"
                        >
                          <FileText className="h-3.5 w-3.5" /> Results
                        </button>
                        <button
                          onClick={() => {
                            if (confirm('Delete this assessment? All questions, submissions, and results will be removed.')) {
                              deleteMutation.mutate(assessment.assessmentId);
                            }
                          }}
                          className="p-1.5 text-red-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors ml-auto"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
=======
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Calendar, Clock, MapPin, Users, Trash2,
  ChevronRight, Search, Code2, Eye, BookOpen, Settings, FileText, Upload
} from 'lucide-react';
import {
  getMyAssessments, deleteAssessment, ensureAssessmentForCourse,
  ASSESSMENT_STATUS,
} from '../../features/assessment/assessmentService';
import api from '../../lib/axios';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import toast from 'react-hot-toast';

export default function ManageAssessmentsPage() {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const [search, setSearch] = useState('');

  // Fetch instructor's courses — the primary entities
  const { data: courses = [], isLoading: loadingCourses } = useQuery({
    queryKey: ['instructor-courses'],
    queryFn: async () => {
      const res = await api.get('/courses/mine');
      return res.data;
    },
  });

  // Fetch existing assessments to overlay status on course cards
  const { data: assessments = [], isLoading: loadingAssessments } = useQuery({
    queryKey: ['instructor-assessments'],
    queryFn: getMyAssessments,
  });

  const deleteMutation = useMutation({
    mutationFn: (id) => deleteAssessment(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      toast.success('Assessment deleted');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Delete failed'),
  });

  // Create a lookup: courseId → assessment
  const assessmentByCourse = {};
  assessments.forEach((a) => {
    if (a.course?.courseId) {
      assessmentByCourse[a.course.courseId] = a;
    }
  });

  const filtered = courses.filter((c) =>
    c.title.toLowerCase().includes(search.toLowerCase())
  );

  const statusColors = {
    DRAFT: 'bg-gray-100 text-gray-600',
    SCHEDULED: 'bg-blue-100 text-blue-700',
    IN_PROGRESS: 'bg-yellow-100 text-yellow-700',
    COMPLETED: 'bg-green-100 text-green-700',
    CANCELLED: 'bg-red-100 text-red-600',
  };

  // Navigate to assessment sub-page, auto-creating assessment if needed
  const handleAction = async (courseId, path) => {
    let assessment = assessmentByCourse[courseId];
    if (!assessment) {
      try {
        assessment = await ensureAssessmentForCourse(courseId);
        queryClient.invalidateQueries({ queryKey: ['instructor-assessments'] });
      } catch (err) {
        toast.error(err.response?.data?.message || 'Failed to set up assessment');
        return;
      }
    }
    navigate(`/instructor/assessments/${assessment.assessmentId}/${path}`);
  };

  if (loadingCourses || loadingAssessments) {
    return <LoadingSpinner message="Loading courses..." className="h-64" />;
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold text-gray-900">Assessments</h1>
          <p className="text-gray-500 mt-1">
            Manage coding assessments for your courses.
          </p>
        </div>
      </div>

      {/* Search */}
      <div className="relative max-w-md">
        <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="w-full pl-9 pr-3 py-2 text-sm border border-gray-300 rounded-lg focus:ring-2 focus:ring-blue-500 focus:border-transparent"
          placeholder="Search courses..."
        />
      </div>

      {/* Course List */}
      {filtered.length === 0 ? (
        <div className="text-center py-16 bg-white rounded-xl border border-gray-200">
          <BookOpen className="h-10 w-10 text-gray-300 mx-auto mb-3" />
          <p className="text-gray-500 font-medium">No courses found</p>
          <p className="text-gray-400 text-sm mt-1">
            Create a course first in{' '}
            <Link to="/instructor/courses" className="text-blue-600 hover:underline">
              My Courses
            </Link>{' '}
            to set up assessments.
          </p>
        </div>
      ) : (
        <div className="space-y-3">
          {filtered.map((course) => {
            const assessment = assessmentByCourse[course.courseId];
            const questionCount = assessment?.questions?.length || 0;

            return (
              <div
                key={course.courseId}
                className="bg-white rounded-xl border border-gray-200 shadow-sm hover:shadow-md transition-shadow"
              >
                <div className="p-5 space-y-3">
                  {/* Course title & assessment status */}
                  <div className="flex items-start justify-between">
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center gap-3">
                        <BookOpen className="h-5 w-5 text-blue-500 shrink-0" />
                        <h3 className="font-semibold text-gray-900 truncate">{course.title}</h3>
                        {assessment ? (
                          <span className={`px-2 py-0.5 text-xs font-semibold rounded-full ${statusColors[assessment.status] || 'bg-gray-100 text-gray-600'}`}>
                            {ASSESSMENT_STATUS[assessment.status]?.label || assessment.status}
                          </span>
                        ) : (
                          <span className="px-2 py-0.5 text-xs font-semibold rounded-full bg-gray-50 text-gray-400 border border-gray-200">
                            No Assessment
                          </span>
                        )}
                      </div>
                      {course.category && (
                        <p className="text-xs text-gray-400 mt-1 ml-8">{course.category}</p>
                      )}
                    </div>
                  </div>

                  {/* Assessment details (if exists) */}
                  {assessment && (
                    <div className="flex flex-wrap items-center gap-4 text-xs text-gray-400 ml-8">
                      <span className="inline-flex items-center gap-1">
                        <Code2 className="h-3.5 w-3.5" />
                        {questionCount} question{questionCount !== 1 ? 's' : ''}
                      </span>
                      {assessment.scheduledAt && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1">
                          <Calendar className="h-3.5 w-3.5" />
                          {new Date(assessment.scheduledAt).toLocaleString()}
                        </span>
                      )}
                      {assessment.durationMinutes && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1">
                          <Clock className="h-3.5 w-3.5" /> {assessment.durationMinutes} mins
                        </span>
                      )}
                      {assessment.venue && assessment.status !== 'DRAFT' && (
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3.5 w-3.5" /> {assessment.venue}
                        </span>
                      )}
                      <span className="inline-flex items-center gap-1">
                        <Users className="h-3.5 w-3.5" />
                        {assessment.bookedSlots || 0}/{assessment.totalSlots} slots
                      </span>
                    </div>
                  )}

                  {/* Actions */}
                  <div className="flex items-center gap-2 ml-8 pt-1">
                    <button
                      onClick={() => handleAction(course.courseId, 'questions')}
                      className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-green-700 bg-green-50 rounded-lg hover:bg-green-100 transition-colors"
                    >
                      <Upload className="h-3.5 w-3.5" /> Questions
                    </button>
                    <button
                      onClick={() => handleAction(course.courseId, 'settings')}
                      className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-gray-600 bg-gray-100 rounded-lg hover:bg-gray-200 transition-colors"
                    >
                      <Settings className="h-3.5 w-3.5" /> Settings
                    </button>
                    <button
                      onClick={() => handleAction(course.courseId, 'students')}
                      className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-blue-600 bg-blue-50 rounded-lg hover:bg-blue-100 transition-colors"
                    >
                      <Eye className="h-3.5 w-3.5" /> Students
                    </button>
                    {assessment && (
                      <>
                        <button
                          onClick={() => handleAction(course.courseId, 'results')}
                          className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-purple-600 bg-purple-50 rounded-lg hover:bg-purple-100 transition-colors"
                        >
                          <FileText className="h-3.5 w-3.5" /> Results
                        </button>
                        <button
                          onClick={() => {
                            if (confirm('Delete this assessment? All questions, submissions, and results will be removed.')) {
                              deleteMutation.mutate(assessment.assessmentId);
                            }
                          }}
                          className="p-1.5 text-red-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors ml-auto"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
>>>>>>> Stashed changes
