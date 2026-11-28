package com.miniprojects.learnandassessportal.dto.obe;

import java.util.List;

public record CourseObeSnapshotResponse(
        Integer courseId,
        List<ProgramOutcomeResponse> programOutcomes,
        List<BloomLevelResponse> bloomLevels,
        List<CourseTopicResponse> topics,
        List<CourseLearningOutcomeResponse> learningOutcomes,
        List<LearningObjectiveResponse> learningObjectives,
        List<CloPoMappingResponse> cloPoMappings,
        List<LearningObjectiveCloMappingResponse> learningObjectiveCloMappings
) {
}
