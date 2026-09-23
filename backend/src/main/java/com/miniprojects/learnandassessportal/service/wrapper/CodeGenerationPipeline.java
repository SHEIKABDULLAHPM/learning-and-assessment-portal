package com.miniprojects.learnandassessportal.service.wrapper;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CodeGenerationPipeline {

    private final Map<String, LanguageWrapperGenerator> generators = new HashMap<>();
    private final JavaWrapperGenerator defaultJavaGenerator;

    public CodeGenerationPipeline(List<LanguageWrapperGenerator> generatorList, JavaWrapperGenerator defaultJavaGenerator) {
        this.defaultJavaGenerator = defaultJavaGenerator;
        for (LanguageWrapperGenerator g : generatorList) {
            generators.put(g.getLanguage().toLowerCase(), g);
        }
    }

    public LanguageWrapperGenerator getGenerator(String language) {
        if (language == null || language.isBlank()) {
            return defaultJavaGenerator;
        }
        String key = language.trim().toLowerCase();
        if (key.equals("python3")) key = "python";
        if (key.equals("c++")) key = "cpp";
        if (key.equals("js")) key = "javascript";

        LanguageWrapperGenerator g = generators.get(key);
        return g != null ? g : defaultJavaGenerator;
    }

    /**
     * Stage 1 & 2: Pre-compilation code validation and normalization.
     */
    public ValidationResult validate(PracticeProblem problem, String studentCode, String language) {
        LanguageWrapperGenerator generator = getGenerator(language);
        return generator.validate(problem, studentCode);
    }

    /**
     * Stage 3 & 4: Wrapper generation and structural validation.
     */
    public WrappedSource wrap(PracticeProblem problem, String studentCode, String language) {
        LanguageWrapperGenerator generator = getGenerator(language);
        WrappedSource wrapped = generator.wrap(problem, studentCode);

        // Stage 4: Structural validation of generated source
        ValidationResult check = CodeDelimiterValidator.validate(wrapped.getSourceCode());
        if (!check.isValid()) {
            throw new IllegalStateException("Internal error: Generated source has unbalanced delimiters: " + check.getErrorMessage());
        }

        return wrapped;
    }
}
