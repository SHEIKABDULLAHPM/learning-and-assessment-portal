package com.miniprojects.learnandassessportal.dto.practice;

import java.util.List;

public class BulkDeletePracticeProblemsRequest {
    private List<Long> problemIds;

    public List<Long> getProblemIds() {
        return problemIds;
    }

    public void setProblemIds(List<Long> problemIds) {
        this.problemIds = problemIds;
    }
}
