import { Link } from 'react-router-dom';
import {
  Monitor,
  Eye,
  Users,
  ShieldAlert,
  ShieldCheck,
  History,
  FileText,
  ArrowRight,
} from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';

const features = [
  {
    icon: Eye,
    title: 'Live Streams',
    description:
      'Monitor student webcam and screen feeds in real time with live alerts and proctoring controls.',
    path: '/instructor/monitoring/streams',
    accent: 'bg-indigo-50 text-indigo-600',
  },
  {
    icon: Users,
    title: 'Assessment Attendances',
    description:
      'The single place to mark students Present or Absent. Students are Absent by default and can only launch once marked Present. Proctoring setup verification is now integrated into attendance roll-call.',
    path: '/instructor/monitoring/attendances',
    accent: 'bg-blue-50 text-blue-600',
  },
  {
    icon: Users,
    title: 'Slot Booked Students',
    description:
      'View all students who have booked assessments across your courses and levels. Filter by course and level to narrow the view. Includes Cancel and Remove operations for active bookings.',
    path: '/instructor/monitoring/slot-booked-students',
    accent: 'bg-teal-50 text-teal-600',
  },
  {
    icon: ShieldAlert,
    title: 'Reattempt & Override',
    description:
      'Resume a stopped/rejected session in place (same attempt) for blocked students.',
    path: '/instructor/monitoring/reattempt',
    accent: 'bg-amber-50 text-amber-600',
  },
  {
    icon: History,
    title: 'Violation Logs',
    description:
      'Comprehensive audit trail of all proctoring violations, warnings, and system events.',
    path: '/instructor/monitoring/logs',
    accent: 'bg-red-50 text-red-600',
  },
  {
    icon: FileText,
    title: 'Students Report',
    description:
      'Per-student assessment results and detailed proctoring reports for your assessments.',
    path: '/instructor/monitoring/students',
    accent: 'bg-emerald-50 text-emerald-600',
  },
];

export default function LiveMonitoringHub() {
  return (
    <div className="space-y-5">
      <PageHeader
        title="Live Monitoring"
        subtitle="Proctoring workspace for your assessments — live streams, attendance roll call, overrides, violation logs, and student reports."
        variant="hero"
        eyebrow="Instructor"
        icon={Monitor}
      />

      <p className="text-sm text-gray-500">
        Select a feature to get started.
      </p>

      <div className="space-y-3">
        {features.map((feature) => {
          const FeatureIcon = feature.icon;
          return (
            <Link
              key={feature.path}
              to={feature.path}
              className="group flex items-center gap-4 rounded-2xl border border-gray-200 bg-white p-4 shadow-sm transition-all hover:border-indigo-200 hover:shadow-md"
            >
              <div
                className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl ${feature.accent}`}
              >
                <FeatureIcon className="h-5 w-5" />
              </div>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-gray-900">{feature.title}</p>
                <p className="mt-0.5 text-sm text-gray-500">{feature.description}</p>
            </div>
            <ArrowRight className="h-4 w-4 shrink-0 text-gray-300 transition-colors group-hover:text-indigo-500" />
            </Link>
          );
        })}
      </div>
    </div>
  );
}