package com.example.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminQueryServiceTest {

    @Test
    void attendanceUsesPresentRecordsOverAllRecordedRowsAndIncludesNoRecordsAsZero() {
        Student alice = student(1L, "Alice", "Computing");
        Student bob = student(2L, "Bob", "Computing");
        Student charlie = student(3L, "Charlie", "Business");
        List<Attendance> attendance = List.of(
                attendance(1L, "Present"),
                attendance(1L, "Absent"),
                attendance(2L, "Present"),
                attendance(2L, "Present"),
                attendance(2L, "Present"),
                attendance(2L, "Present"),
                attendance(2L, "Absent")
        );

        AdminQueryService service = service(
                List.of(alice, bob, charlie), attendance, List.of(), List.of());

        AdminQueryService.QueryResult below75 =
                service.answer("Show students whose attendance is below 75%");
        AdminQueryService.QueryResult between75And80 =
                service.answer("Show students with attendance between 75% and 80%");

        assertEquals("ATTENDANCE_BELOW_THRESHOLD", below75.type());
        assertEquals(List.of("Charlie", "Alice"), below75.data().stream()
                .map(row -> row.get("name"))
                .toList());
        assertEquals(50.0, below75.data().get(1).get("attendancePercentage"));
        assertEquals(80.0, between75And80.data().get(0).get("attendancePercentage"));
        assertEquals("Bob", between75And80.data().get(0).get("name"));
    }

    @Test
    void topPerformersAreRankedByTotalMarksOverMaximumMarks() {
        Student alice = student(1L, "Alice", "Computing");
        Student bob = student(2L, "Bob", "Business");
        List<Mark> marks = List.of(
                mark(1L, 8.0, 10.0),
                mark(2L, 90.0, 100.0)
        );

        AdminQueryService service = service(List.of(alice, bob), List.of(), marks, List.of());
        AdminQueryService.QueryResult result = service.answer("Show the top 10 performing students");

        assertEquals("TOP_PERFORMING_STUDENTS", result.type());
        assertEquals("Bob", result.data().get(0).get("name"));
        assertEquals(90.0, result.data().get(0).get("averagePercentage"));
    }

    @Test
    void pendingFeeBalancesAreGroupedByStudent() {
        Student alice = student(1L, "Alice", "Computing");
        List<Fee> fees = List.of(
                fee(1L, 1000.0, 250.0),
                fee(1L, 400.0, 100.0)
        );

        AdminQueryService service = service(List.of(alice), List.of(), List.of(), fees);
        AdminQueryService.QueryResult result = service.answer("Which students have pending fees?");

        assertEquals("PENDING_FEES", result.type());
        assertEquals(1050.0, result.data().get(0).get("pendingAmount"));
        assertTrue(result.verifiedContext().contains("1050.0"));
        assertTrue(result.verifiedContext().contains("Alice"));
        assertFalse(result.verifiedContext().contains("studentId"));
    }

    @Test
    void studentOverviewIncludesNamesInVerifiedFactsAndStructuredRows() {
        Student alice = student(1L, "Alice", "Computing");
        Student bob = student(2L, "Bob", "Business");
        AdminQueryService service = service(List.of(alice, bob), List.of(), List.of(), List.of());

        AdminQueryService.QueryResult result =
                service.answer("Give me an overview of student records");

        assertEquals("STUDENT_OVERVIEW", result.type());
        assertEquals(List.of("Bob", "Alice"), result.data().stream()
                .map(row -> row.get("name"))
                .toList());
        assertTrue(result.verifiedContext().contains("Alice"));
        assertTrue(result.verifiedContext().contains("Bob"));
        assertFalse(result.verifiedContext().contains("studentId"));
    }

    @Test
    void explicitStudentListIntentReturnsNamesInsteadOfDepartmentCounts() {
        Student alice = student(1L, "Alice", "Computing");
        Student bob = student(2L, "Bob", "Business");
        AdminQueryService service = service(List.of(alice, bob), List.of(), List.of(), List.of());

        AdminQueryService.QueryResult result = service.answer("List of students with name");

        assertEquals("STUDENT_LIST", result.type());
        assertEquals(List.of("Bob", "Alice"), result.data().stream()
                .map(row -> row.get("name"))
                .toList());
        assertTrue(result.verifiedContext().contains("Alice"));
        assertTrue(result.verifiedContext().contains("Bob"));
    }

    private AdminQueryService service(
            List<Student> students,
            List<Attendance> attendance,
            List<Mark> marks,
            List<Fee> fees) {
        StudentRepository studentRepository = mock(StudentRepository.class);
        AttendanceRepository attendanceRepository = mock(AttendanceRepository.class);
        MarkRepository markRepository = mock(MarkRepository.class);
        FeeRepository feeRepository = mock(FeeRepository.class);
        NoticeRepository noticeRepository = mock(NoticeRepository.class);
        when(studentRepository.findAll()).thenReturn(students);
        when(attendanceRepository.findAll()).thenReturn(attendance);
        when(markRepository.findAll()).thenReturn(marks);
        when(feeRepository.findAll()).thenReturn(fees);
        when(noticeRepository.count()).thenReturn(0L);
        return new AdminQueryService(
                studentRepository,
                attendanceRepository,
                markRepository,
                feeRepository,
                noticeRepository,
                new ObjectMapper()
        );
    }

    private Student student(Long id, String name, String department) {
        Student student = new Student();
        student.setId(id);
        student.setName(name);
        student.setDepartment(department);
        student.setStatus("Active");
        return student;
    }

    private Attendance attendance(Long studentId, String status) {
        Attendance attendance = new Attendance();
        attendance.setStudentId(studentId);
        attendance.setStatus(status);
        attendance.setAttendanceDate(LocalDate.of(2026, 1, 1));
        return attendance;
    }

    private Mark mark(Long studentId, Double obtained, Double maximum) {
        Mark mark = new Mark();
        mark.setStudentId(studentId);
        mark.setMarksObtained(obtained);
        mark.setMaxMarks(maximum);
        return mark;
    }

    private Fee fee(Long studentId, Double amount, Double paid) {
        Fee fee = new Fee();
        fee.setStudentId(studentId);
        fee.setAmount(amount);
        fee.setPaidAmount(paid);
        return fee;
    }
}
