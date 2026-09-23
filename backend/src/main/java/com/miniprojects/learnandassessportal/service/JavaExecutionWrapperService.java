package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.service.wrapper.JavaWrapperGenerator;
import com.miniprojects.learnandassessportal.service.wrapper.WrappedSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Backward-compatible facade delegating to {@link JavaWrapperGenerator}.
 */
@Service
@RequiredArgsConstructor
public class JavaExecutionWrapperService {

    private final JavaWrapperGenerator javaWrapperGenerator;

    /**
     * Synthesizes complete compilable Java source code containing the student's logic
     * inside a Solution class and a driver class Main.
     *
     * @param problem the practice problem containing signature metadata
     * @param studentSourceCode the code typed by the student
     * @return compilable Java code ready for Judge0 compilation
     */
    public String wrapStudentCode(PracticeProblem problem, String studentSourceCode) {
        WrappedSource wrapped = javaWrapperGenerator.wrap(problem, studentSourceCode != null ? studentSourceCode : "");
        return wrapped.getSourceCode();
    }
}
