import { Link } from 'react-router-dom';
import { ShieldCheck, Users, MonitorCog } from 'lucide-react';

export default function AdminDashboardPage() {
  return (
    <main className="min-h-screen bg-slate-50 p-6 md:p-10">
      <div className="mx-auto max-w-5xl space-y-6">
        <header className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="flex items-center gap-3">
            <ShieldCheck className="h-6 w-6 text-indigo-600" />
            <h1 className="text-2xl font-semibold text-slate-900">Admin Dashboard</h1>
          </div>
          <p className="mt-2 text-sm text-slate-600">
            Central entry point for administration actions. Use instructor and faculty modules for operational workflows.
          </p>
        </header>

        <section className="grid gap-4 md:grid-cols-2">
          <Link
            to="/instructor/dashboard"
            className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition hover:shadow-md"
          >
            <div className="flex items-center gap-2 text-indigo-700">
              <Users className="h-5 w-5" />
              <h2 className="text-base font-semibold">Instructor Operations</h2>
            </div>
            <p className="mt-2 text-sm text-slate-600">Manage courses, modules, quizzes, and assessments.</p>
          </Link>

          <Link
            to="/faculty/proctoring"
            className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition hover:shadow-md"
          >
            <div className="flex items-center gap-2 text-indigo-700">
              <MonitorCog className="h-5 w-5" />
              <h2 className="text-base font-semibold">Proctoring Oversight</h2>
            </div>
            <p className="mt-2 text-sm text-slate-600">Review live exam sessions, violations, and approvals.</p>
          </Link>
        </section>
      </div>
    </main>
  );
}
