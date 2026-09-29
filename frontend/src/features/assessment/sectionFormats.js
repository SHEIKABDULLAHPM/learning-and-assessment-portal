// One place that answers "what formats does this assessment actually contain?".
//
// Every page used to reach for `assessment.sections[0]` (or fall back to
// `assessment.category`) to render a category/type badge. That silently hid
// every section after the first, so a paper with a Coding section and an MCQ
// section was labelled with just whichever happened to come first — which is how
// a multi-section assessment ends up looking like a single-format one. The
// assessment-level category is still preferred when it is set, because that is
// the paper's declared intent; the sections are the fallback and the source of
// truth when there is no assessment-level declaration.

const FORMAT_LABELS = {
  coding: 'Coding',
  mcq: 'MCQ',
  linux: 'Linux',
};

export function formatLabel(format) {
  return FORMAT_LABELS[format] || 'Mixed';
}

export function assessmentSections(assessment) {
  return Array.isArray(assessment?.sections) ? assessment.sections : [];
}

/**
 * The distinct formats present across the assessment's sections.
 * @returns {{format: string, label: string, sectionTitles: string[]}[]}
 */
export function distinctSectionFormats(assessment) {
  const groups = new Map();
  for (const section of assessmentSections(assessment)) {
    // Fall back to the section's own category/type name when the derived
    // questionFormat is absent (legacy payloads, or a section with no category
    // configured yet) so the section is never rendered as a nameless blank.
    const declared = [section?.category?.name, section?.type?.name]
      .filter(Boolean)
      .join(' ')
      .toLowerCase();
    let format = section?.questionFormat;
    if (!format) {
      if (declared.includes('mcq') || declared.includes('objective') || declared.includes('multiple choice')) {
        format = 'mcq';
      } else if (declared.includes('linux') || declared.includes('command line') || declared.includes('system administration')) {
        format = 'linux';
      } else if (declared.includes('coding')) {
        format = 'coding';
      }
    }
    const key = format || 'unset';
    if (!groups.has(key)) groups.set(key, { format: key, label: formatLabel(key), sectionTitles: [] });
    groups.get(key).sectionTitles.push(section?.title || 'Untitled section');
  }
  return [...groups.values()];
}

/**
 * A short, honest label for a card/badge. Identical to the old single-format
 * output when an assessment has one format, and never omits a section.
 */
export function assessmentFormatSummary(assessment) {
  const formats = distinctSectionFormats(assessment);
  if (formats.length === 0) {
    const declared = assessment?.category?.name || assessment?.type?.name;
    return declared ? { label: declared, isMixed: false, formats: [] } : null;
  }
  if (formats.length === 1) {
    // A lone section still has a real category/type worth showing when the
    // section itself did not declare one.
    const only = assessmentSections(assessment)[0];
    const label = formats[0].label !== 'Mixed'
      ? formats[0].label
      : (only?.category?.name || only?.type?.name || 'Mixed');
    return { label, isMixed: false, formats };
  }
  return {
    label: `${formats.map((f) => f.label).join(' + ')} (${formats.length} formats)`,
    isMixed: true,
    formats,
  };
}
