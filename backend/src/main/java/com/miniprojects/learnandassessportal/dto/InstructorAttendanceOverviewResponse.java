package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * The cross-course roll-call: every student waiting to be marked PRESENT on any assessment
 * the caller may see.
 *
 * <p>An instructor running several papers cannot use the per-assessment sheet to answer
 * "who still needs marking?" — that means opening each paper in turn. This flattens the
 * live seats across all of them into one list, ordered by booked slot start so the next
 * class to walk in appears first.</p>
 *
 * <p>Rows reuse {@link InstructorAttendanceResponse.Row}, so a row looks and behaves the
 * same here as on a single-assessment sheet; the only difference is that each row now has
 * to name its own course and assessment, because rows from several papers sit together.</p>
 *
 * <p>Read-only. Marking goes through the per-assessment endpoint, which re-checks ownership
 * for each booking.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstructorAttendanceOverviewResponse {

    /** Same totals shape as a single sheet, so the UI renders one progress bar for both. */
    private InstructorAttendanceResponse.Summary summary;

    private List<InstructorAttendanceResponse.Row> rows;
}