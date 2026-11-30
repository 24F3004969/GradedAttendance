package org.graded_classes.graded_attendance.controller.quiz.model;

public record TopicPerformanceRow(
        int topicId,
        String topicName,
        int totalQuestions,
        int attemptedQuestions,
        int correctAnswers,
        int wrongAnswers,
        int marksObtain,
        int totalMarks,
        String databaseRemark
) {
    public double percentage() {
        if (totalMarks <= 0) {
            return 0;
        }

        return (marksObtain * 100.0) / totalMarks;
    }

    public int unattemptedQuestions() {
        return Math.max(0, totalQuestions - attemptedQuestions);
    }

    public String calculatedRemark() {
        double percentage = percentage();

        if (percentage >= 85) {
            return "Excellent";
        }

        if (percentage >= 75) {
            return "Strong";
        }

        if (percentage >= 60) {
            return "Good";
        }

        if (percentage >= 50) {
            return "Satisfactory";
        }

        if (percentage >= 35) {
            return "Needs Improvement";
        }

        return "Critical";
    }
}