import PageHeader from '../../components/common/PageHeader';
import PracticeProblemsSection from '../../components/instructor/PracticeProblemsSection';
import { Code2 } from 'lucide-react';

export default function PracticeProblemsPage() {
  return (
    <div>
      <PageHeader
        variant="hero"
        eyebrow="Question Bank"
        icon={Code2}
        title="Practice Problems"
        subtitle="Create and manage coding practice problems for your students. Problems will appear in the student Practice section."
      />
      <PracticeProblemsSection />
    </div>
  );
}
