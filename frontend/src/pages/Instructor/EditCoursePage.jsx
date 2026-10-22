import { useState, useRef, useCallback, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { courseSchema } from '../../features/instructor/schemas';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import api from '../../lib/axios';
import toast from 'react-hot-toast';
import { Save, Loader2, Upload, X, Pencil } from 'lucide-react';
import Input from '../../components/ui/Input';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';

// Raster image types only. SVG is excluded because it is a script-capable
// document format and would be a stored XSS vector when served from the app's
// origin. The backend rejects SVG uploads for the same reason.
const ACCEPTED_IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp'];
const ACCEPTED_EXTENSIONS = '.png,.jpg,.jpeg,.gif,.webp';
const MAX_IMAGE_SIZE = 5 * 1024 * 1024;

export default function EditCoursePage() {
  const { courseId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const fileInputRef = useRef(null);

  const [localPreview, setLocalPreview] = useState('');
  const [pendingFile, setPendingFile] = useState(null);
  const [dragOver, setDragOver] = useState(false);
  const [uploading, setUploading] = useState(false);

  // Load Course Data via TanStack Query
  const { data: courseData, isLoading: loadingCourse } = useQuery({
    queryKey: ['instructor-course-edit', courseId],
    queryFn: async () => {
      const { data } = await api.get(`/courses/${courseId}`);
      return data;
    },
    enabled: !!courseId,
    retry: 1,
  });

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(courseSchema),
  });

  // Populate form when course data loads
  useEffect(() => {
    if (courseData) {
      setValue('title', courseData.title);
      setValue('category', courseData.category);
      setValue('description', courseData.description);
      setValue('thumbnail', courseData.thumbnail || '');
      setLocalPreview(courseData.thumbnail || '');
    }
  }, [courseData, setValue]);

  // NOTE: no early return may sit above this point — every hook below must run
  // unconditionally on every render. The loading gate lives just before the
  // final return instead.
  const validateFile = useCallback((file) => {
    if (!ACCEPTED_IMAGE_TYPES.includes(file.type)) {
      const ext = file.name.split('.').pop().toLowerCase();
      if (!['png', 'jpg', 'jpeg', 'gif', 'webp'].includes(ext)) {
        toast.error('Unsupported format. Use PNG, JPEG, GIF, or WebP.');
        return false;
      }
    }
    if (file.size > MAX_IMAGE_SIZE) {
      toast.error('Image must be 5 MB or smaller.');
      return false;
    }
    return true;
  }, []);

  const handleFileSelect = useCallback((file) => {
    if (!validateFile(file)) return;
    setPendingFile(file);
    const reader = new FileReader();
    reader.onload = (e) => setLocalPreview(e.target.result);
    reader.readAsDataURL(file);
  }, [validateFile]);

  const handleDrop = useCallback((e) => {
    e.preventDefault();
    setDragOver(false);
    const file = e.dataTransfer.files?.[0];
    if (file) handleFileSelect(file);
  }, [handleFileSelect]);

  const handleRemoveImage = useCallback(async () => {
    try {
      await api.delete(`/courses/${courseId}/image`);
      setValue('thumbnail', '');
      setLocalPreview('');
      setPendingFile(null);
      toast.success('Image removed');
      queryClient.invalidateQueries({ queryKey: ['instructor-courses'] });
    } catch {
      toast.error('Failed to remove image');
    }
  }, [courseId, setValue, queryClient]);

  const onSubmit = async (data) => {
    try {
      await api.put(`/courses/${courseId}`, data);
      toast.success('Course updated successfully!');

      // Upload image if a new file was selected
      if (pendingFile) {
        setUploading(true);
        try {
          const formData = new FormData();
          formData.append('file', pendingFile);
          const { data: imgResult } = await api.post(`/courses/${courseId}/image`, formData, {
            headers: { 'Content-Type': 'multipart/form-data' },
          });
          setValue('thumbnail', imgResult.imageUrl);
        } catch {
          toast.error('Course saved but image upload failed');
        } finally {
          setUploading(false);
        }
      }

      queryClient.invalidateQueries({ queryKey: ['instructor-courses'] });
      queryClient.invalidateQueries({ queryKey: ['instructor-course-edit', courseId] });
      queryClient.invalidateQueries({ queryKey: ['course-details', courseId] });
      queryClient.invalidateQueries({ queryKey: ['course-player', courseId] });
      queryClient.invalidateQueries({ queryKey: ['my-courses'] });
      navigate('/instructor/courses');
    } catch {
      toast.error('Failed to update course');
    }
  };

  if (loadingCourse) return <LoadingSpinner message="Loading course..." className="h-64" />;

  return (
    <div className="max-w-3xl mx-auto">
      <PageHeader
        title="Edit Course Settings"
        backTo="/instructor/courses"
        backLabel="Back to Courses"
      />

      <div className="bg-white rounded-2xl shadow-sm border border-gray-200 overflow-hidden">
        <form onSubmit={handleSubmit(onSubmit)} className="p-6 space-y-6">
          {/* Course Image Upload */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1.5">Course Image</label>
            <p className="text-xs text-gray-400 mb-3">
              Upload a thumbnail for this course. Supported: PNG, JPEG, GIF, WebP (max 5 MB).
            </p>

            {localPreview ? (
              <div className="relative group">
                <div className="w-full h-44 rounded-xl border border-gray-200 overflow-hidden bg-gray-50">
                  <img
                    src={localPreview}
                    alt="Course thumbnail preview"
                    className="w-full h-full object-cover"
                    onError={(e) => { e.target.style.display = 'none'; }}
                  />
                </div>
                <div className="absolute top-2 right-2 flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    className="p-1.5 rounded-lg bg-white/90 text-gray-600 hover:text-indigo-600 hover:bg-white shadow-sm border border-gray-200 transition-all"
                    title="Change image"
                  >
                    <Pencil className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={handleRemoveImage}
                    className="p-1.5 rounded-lg bg-white/90 text-gray-600 hover:text-red-600 hover:bg-white shadow-sm border border-gray-200 transition-all"
                    title="Remove image"
                  >
                    <X className="h-3.5 w-3.5" />
                  </button>
                </div>
                {pendingFile && (
                  <p className="text-xs text-indigo-600 mt-2 font-medium">
                    ✓ New image selected — will be uploaded on save
                  </p>
                )}
              </div>
            ) : (
              <div
                onDrop={handleDrop}
                onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
                onDragLeave={() => setDragOver(false)}
                onClick={() => fileInputRef.current?.click()}
                className={`
                  w-full h-40 rounded-xl border-2 border-dashed cursor-pointer
                  flex flex-col items-center justify-center gap-2 transition-all
                  ${dragOver
                    ? 'border-indigo-400 bg-indigo-50/50'
                    : 'border-gray-200 bg-gray-50/50 hover:border-indigo-300 hover:bg-indigo-50/30'
                  }
                `}
              >
                <div className="p-2.5 rounded-xl bg-indigo-100/60">
                  <Upload className="h-5 w-5 text-indigo-500" />
                </div>
                <div className="text-center">
                  <p className="text-sm font-medium text-gray-600">
                    Click to upload or drag & drop
                  </p>
                  <p className="text-xs text-gray-400 mt-0.5">
                    PNG, JPEG, GIF, or WebP · Max 5 MB
                  </p>
                </div>
              </div>
            )}

            <input
              ref={fileInputRef}
              type="file"
              accept={ACCEPTED_EXTENSIONS}
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (file) handleFileSelect(file);
                e.target.value = '';
              }}
              className="hidden"
            />
          </div>

          <Input label="Course Title" error={errors.title} {...register('title')} />

          <div className="space-y-1">
            <label className="block text-sm font-medium text-gray-700">Category</label>
            <select
              {...register('category')}
              className="block w-full rounded-lg border border-gray-300 shadow-sm p-2.5 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500 text-sm"
            >
              <option value="Programming">Programming</option>
              <option value="Data Science">Data Science</option>
              <option value="Web Development">Web Development</option>
              <option value="Design">Design</option>
              <option value="Domain">Domain</option>
              <option value="Data Structure">Data Structure</option>
            </select>
          </div>

          <div className="space-y-1">
            <label className="block text-sm font-medium text-gray-700">Description</label>
            <textarea
              rows={4}
              {...register('description')}
              className="block w-full rounded-lg border border-gray-300 shadow-sm p-2.5 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500 text-sm resize-y outline-none"
            />
          </div>

          <div className="pt-4 border-t flex justify-end gap-3">
            <button
              type="button"
              onClick={() => navigate('/instructor/courses')}
              className="px-4 py-2.5 text-gray-700 hover:bg-gray-100 rounded-lg text-sm font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isSubmitting || uploading}
              className="inline-flex items-center px-5 py-2.5 bg-indigo-600 text-white rounded-lg hover:bg-indigo-700 disabled:opacity-50 text-sm font-medium"
            >
              {(isSubmitting || uploading) ? <Loader2 className="animate-spin mr-2 h-4 w-4" /> : <Save className="mr-2 h-4 w-4" />}
              Save Changes
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
