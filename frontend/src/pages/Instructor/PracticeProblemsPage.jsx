import PageHeader from '../../components/common/PageHeader';
import PracticeProblemsSection from '../../components/instructor/PracticeProblemsSection';

export default function PracticeProblemsPage() {
  return (
    <div>
      <PageHeader
        title="Practice Problems"
        subtitle="Create and manage coding practice problems for your students. Problems will appear in the student Practice section."
      />
      <PracticeProblemsSection />
    </div>
  );
}
