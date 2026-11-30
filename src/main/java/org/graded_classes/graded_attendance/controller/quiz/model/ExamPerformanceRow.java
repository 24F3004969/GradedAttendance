package org.graded_classes.graded_attendance.controller.quiz.model;


public record ExamPerformanceRow(
        int examId,
        String examLabel,
        String examDate,
        int marksObtain,
        int totalMarks
) {
    public double percentage() {
        if (totalMarks <= 0) {
            return 0;
        }

        return marksObtain * 100.0 / totalMarks;
    }
}