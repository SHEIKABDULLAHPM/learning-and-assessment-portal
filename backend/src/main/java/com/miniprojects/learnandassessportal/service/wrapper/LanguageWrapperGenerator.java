package com.miniprojects.learnandassessportal.service.wrapper;

import com.miniprojects.learnandassessportal.model.PracticeProblem;

public interface LanguageWrapperGenerator {
    /** Language key e.g. "java", "python", "c", "cpp", "javascript" */
    String getLanguage();

    /** Pre-compilation validation for the language */
    ValidationResult validate(PracticeProblem problem, String studentCode);

    /** Generates complete, compilable/executable source code */
    WrappedSource wrap(PracticeProblem problem, String studentCode);
}
