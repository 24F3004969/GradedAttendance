package org.graded_classes.graded_attendance.controller.leaderboard;


import org.graded_classes.graded_attendance.GradedResourceLoader;
import org.graded_classes.graded_attendance.data.GradedDataLoader;
import org.graded_classes.graded_attendance.data.Student;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;


public class StudentDataLoader {
    private final LinkedHashMap<String, StudentScore> studentLinkedHashMap = new LinkedHashMap<>(20);
    GradedDataLoader gradedDataLoader;

    public LinkedHashMap<String, StudentScore> getStudentLinkedHashMap() {
        return studentLinkedHashMap;
    }

    public List<StudentScore> getSortedStudentList() {
        List<StudentScore> list = new ArrayList<>(studentLinkedHashMap.values());
        list.sort(Comparator.comparing(StudentScore::points, Comparator.reverseOrder()));
        return list;
    }

    public List<StudentScore> getStudentList() {
        return new ArrayList<>(studentLinkedHashMap.values());
    }

    public StudentDataLoader(LinkedHashMap<String, Student> studentLinkedHashMap, GradedDataLoader gradedDataLoader) {
        this.gradedDataLoader=gradedDataLoader;
         for (String key : studentLinkedHashMap.keySet()) {
             Student student = studentLinkedHashMap.get(key);
             this.studentLinkedHashMap.put(key,new StudentScore(student.ed_no(),student.name(),student._class(),student.points));
         }
    }



}
